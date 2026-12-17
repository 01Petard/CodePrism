/*
[INPUT]: 已登记的本地 Git 仓库
[OUTPUT]: 分支、提交及受大小限制的补丁
[POS]: 隔离原生 Git 进程
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.client;

import com.codeprism.model.response.CommitResp;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static java.nio.charset.StandardCharsets.UTF_8;

@Component
public class GitClient {
    public static final String DIFF_HEADER = "diff --git ";
    public static final String NEW_FILE_HEADER = "+++ b/";
    public static final String WORKTREE = "worktree";
    public static final String BRANCH_PREFIX = "branch:";
    private static final int PAGE_SIZE = 60;
    private static final int MAX_PAGE = 100_000;
    private static final int MAX_OUTPUT = 512_000;
    private static final int NETWORK_TIMEOUT_SECONDS = 120;
    private static final int LOCAL_TIMEOUT_SECONDS = 12;
    private static final String COMMIT_ID = "[a-f0-9]{40}|[a-f0-9]{64}";

    public Path root(String input) throws IOException {
        if (input.isBlank() || !Path.of(input).isAbsolute()) {
            throw new IllegalArgumentException("请输入仓库绝对路径");
        }
        Path dir = Path.of(input).toRealPath();
        if (!run(dir, "rev-parse", "--show-toplevel").stripTrailing().equals(dir.toString())) {
            throw new IllegalArgumentException("请选择 Git 仓库根目录");
        }
        return dir;
    }

    public List<String> branches(Path dir) {
        return run(dir, "for-each-ref", "--format=%(refname:short)", "refs/heads", "refs/remotes").lines().toList();
    }

    public List<CommitResp> commits(Path dir, String branch, int page) {
        if (branch.startsWith("-") || !branch.equals("HEAD") && !branches(dir).contains(branch)) {
            throw new IllegalArgumentException("分支不存在");
        }
        String ref = branch.equals("HEAD") ? branch :
                run(dir, "rev-parse", "--symbolic-full-name", branch).strip();
        if (page < 0 || page > MAX_PAGE) {
            throw new IllegalArgumentException("页码无效");
        }
        String history = run(dir, "log", "-" + PAGE_SIZE, "--skip=" + (page * PAGE_SIZE), "--format=%H%x00%an%x00%as%x00%s", ref, "--");
        return history.lines().map(line -> {
            String[] fields = line.split("\0", -1);
            return new CommitResp(fields[0], fields[1], fields[2], fields[3]);
        }).toList();
    }

    public String resolve(Path dir, String ref) {
        if (ref.startsWith("-") || !branches(dir).contains(ref)) {
            throw new IllegalArgumentException("未知分支");
        }
        return run(dir, "rev-parse", "--verify", ref + "^{commit}").strip();
    }

    public String patch(Path dir, String target, String base) {
        List<String> args = new ArrayList<>();
        if (target.equals(GitClient.WORKTREE)) {
            args.addAll(List.of("diff", "HEAD"));
        } else if (target.startsWith(GitClient.BRANCH_PREFIX)) {
            var refs = branches(dir);
            String head = target.substring(GitClient.BRANCH_PREFIX.length());
            if (!refs.contains(head) || !refs.contains(base) || head.startsWith("-") || base.startsWith("-")) {
                throw new IllegalArgumentException("请选择有效的两个分支");
            }
            args.addAll(List.of("diff", base + "..." + head));
        } else {
            if (!target.matches(COMMIT_ID)) {
                throw new IllegalArgumentException("请选择有效提交");
            }
            if (!base.isEmpty()) {
                if (!base.matches(COMMIT_ID)) {
                    throw new IllegalArgumentException("基准提交无效");
                }
                args.addAll(List.of("diff", base + "^{commit}", target + "^{commit}"));
            } else {
                args.addAll(List.of("show", "--format=", "--first-parent", "--diff-merges=first-parent",
                        "--root", target + "^{commit}"));
            }
        }
        args.addAll(List.of("--no-ext-diff", "--no-textconv", "--no-color", "--"));
        String patch = run(dir, args.toArray(String[]::new));
        if (!target.equals(GitClient.WORKTREE)) {
            return patch;
        }
        StringBuilder result = new StringBuilder(patch);
        for (String name : run(dir, "ls-files", "--others", "--exclude-standard", "-z").split("\0")) {
            if (name.isBlank() || name.contains("\n") || name.startsWith(".env") || dir.resolve(name).equals(Path.of("src/main/resources/application.yml").toAbsolutePath())) {
                continue;
            }
            Path file = dir.resolve(name);
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            try {
                if (Files.size(file) > MAX_OUTPUT || result.length() > MAX_OUTPUT) {
                    throw new IllegalArgumentException("工作区过大，请缩小范围");
                }
                result.append(run(dir, "diff", "--no-index", "--no-ext-diff", "--no-textconv", "--", "/dev/null", name));
            } catch (IOException e) {
                throw new IllegalArgumentException("无法读取新增文件");
            }
        }
        return result.toString();
    }

    public String run(Path dir, String... args) {
        var command = new ArrayList<>(List.of("git", "--no-pager", "--no-lazy-fetch", "-c",
                "core.quotePath=false", "-c", "core.fsmonitor=false"));
        command.addAll(List.of(args));
        try {
            var builder = new ProcessBuilder(command).directory(dir.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
            builder.environment().keySet().removeIf(k -> !Set.of("PATH", "HOME", "LANG", "TMPDIR", "SSH_AUTH_SOCK").contains(k));
            builder.environment().put("GIT_TERMINAL_PROMPT", "0");
            builder.environment().put("GIT_SSH_COMMAND", "ssh -o BatchMode=yes -o StrictHostKeyChecking=yes");
            Process child = builder.start();
            try {
                var read = new FutureTask<>(() -> child.getInputStream().readNBytes(MAX_OUTPUT + 1));
                Thread.startVirtualThread(read);
                byte[] output = read.get(args[0].equals("clone") || args[0].equals("fetch") ? NETWORK_TIMEOUT_SECONDS : LOCAL_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                if (output.length > MAX_OUTPUT) {
                    throw new IllegalArgumentException("内容超过 500 KB，请缩小比较范围");
                }
                if (!child.waitFor(2, TimeUnit.SECONDS) || (child.exitValue() != 0 && !(child.exitValue() == 1 && Arrays.asList(args).contains("--no-index")))) {
                    throw new IllegalArgumentException("Git 读取失败，请确认仓库已有提交且版本存在");
                }
                return new String(output, UTF_8);
            } finally {
                child.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("Git 读取中断");
        } catch (IOException | TimeoutException | ExecutionException e) {
            throw new IllegalArgumentException("无法读取 Git，请检查路径、权限和 Git 版本");
        }
    }
}
