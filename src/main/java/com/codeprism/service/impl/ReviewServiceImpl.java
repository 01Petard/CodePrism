/*
[INPUT]: ProjectService, GitClient, ReviewMapper, IssueMapper, Settings, Reviewer
[OUTPUT]: 提供评审提交、进度查询和问题跟踪
[POS]: 业务服务实现
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.codeprism.client.GitClient;
import com.codeprism.config.Settings;
import com.codeprism.enums.IssueState;
import com.codeprism.enums.ReviewStatus;
import com.codeprism.mapper.IssueMapper;
import com.codeprism.mapper.ReviewMapper;
import com.codeprism.model.entity.IssueDO;
import com.codeprism.model.entity.ReviewDO;
import com.codeprism.model.request.RunReq;
import com.codeprism.model.response.IssueResp;
import com.codeprism.model.response.ProgressResp;
import com.codeprism.model.response.ReviewResp;
import com.codeprism.model.response.ReviewSummaryResp;
import com.codeprism.service.ProjectService;
import com.codeprism.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@Service
@RequiredArgsConstructor
public class ReviewServiceImpl implements ReviewService {
    private static final int CONTEXT_LIMIT = 16_000;
    private static final String GUIDELINES = "AGENTS.md";
    private static final String BINARY_MARKER = "Binary files ";

    private final ProjectService projects;
    private final GitClient git;
    private final ReviewMapper reviews;
    private final IssueMapper issues;
    private final Settings settings;
    private final Reviewer reviewer;

    @Override
    public long start(long id, RunReq req) throws IOException {
        Path dir = projects.path(id);
        String revision = req.base().isEmpty() ? req.target() : req.base() + ".." + req.target();
        String actual;
        if (req.target().equals(GitClient.WORKTREE) && dir.startsWith(Path.of(settings.workspace()).toAbsolutePath().normalize())) {
            throw new IllegalArgumentException("远程镜像仅支持提交和分支评审");
        }
        if (req.target().startsWith(GitClient.BRANCH_PREFIX)) {
            String head = git.resolve(dir, req.target().substring(GitClient.BRANCH_PREFIX.length()));
            String ancestor = git.run(dir, "merge-base", git.resolve(dir, req.base()), head).strip();
            revision = ancestor + ".." + head;
            actual = git.patch(dir, head, ancestor);
        } else {
            actual = git.patch(dir, req.target(), req.base());
        }
        if (!actual.equals(req.patch())) {
            throw new IllegalArgumentException("差异已变更，请刷新后再次确认");
        }
        var sections = actual.split("(?m)(?=^" + GitClient.DIFF_HEADER + ")");
        StringBuilder selected = new StringBuilder();
        StringBuilder skipped = new StringBuilder();
        for (int i = 0; i < sections.length; i++) {
            if (req.files().contains(i) && !sections[i].contains(BINARY_MARKER)) {
                selected.append(sections[i]);
            } else {
                skipped.append(sections[i].lines().findFirst().orElse("")).append(
                        sections[i].contains(BINARY_MARKER) ? " · 二进制文件\n" : " · 未选择\n");
            }
        }
        String instructions = settings.instructions();
        if (req.deep()) {
            instructions += "\n深度评审，逐条分析触发条件及跨文件影响。";
        }
        Path guide = dir.resolve(GUIDELINES);
        if (req.guidelines() && !req.target().equals(GitClient.WORKTREE)) {
            String commit = revision.substring(revision.lastIndexOf('.') + 1);
            if (!git.run(dir, "ls-tree", "--name-only", commit, "--", GUIDELINES).isBlank()) {
                String guideText = git.run(dir, "show", commit + ":" + GUIDELINES);
                if (guideText.length() > CONTEXT_LIMIT) {
                    throw new IllegalArgumentException("项目规范超过 " + CONTEXT_LIMIT + " 字符");
                }
                instructions += "\n项目规范参考：\n" + guideText;
            }
        } else if (req.guidelines() && Files.isRegularFile(guide, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.size(guide) > CONTEXT_LIMIT) {
                throw new IllegalArgumentException("项目规范超过 16 KB");
            }
            instructions += "\n项目规范参考：\n" + Files.readString(guide);
        }
        if (req.deep()) {
            var context = new StringBuilder();
            String head = revision.substring(revision.lastIndexOf('.') + 1);
            for (String line : selected.toString().lines().filter(l -> l.startsWith(GitClient.NEW_FILE_HEADER)).toList()) {
                String file = line.substring(GitClient.NEW_FILE_HEADER.length()).stripTrailing();
                if (file.contains("..") || file.startsWith("/") || !file.matches(".*[.](java|kt|py|ts|js|go|rs|vue|sql)")) {
                    continue;
                }
                String content;
                if (head.equals(GitClient.WORKTREE)) {
                    Path candidate = dir.resolve(file).toRealPath();
                    if (!candidate.startsWith(dir) || Files.size(candidate) > CONTEXT_LIMIT) {
                        continue;
                    }
                    content = Files.readString(candidate);
                } else {
                    try {
                        content = git.run(dir, "show", head + ":" + file);
                    } catch (IllegalArgumentException ignored) {
                        continue;
                    }
                }
                if (content.length() + context.length() <= CONTEXT_LIMIT) {
                    context.append("\n").append(file).append("\n").append(content);
                }
            }
            instructions += "\n选中文件上下文：" + context;
        }
        return reviewer.submit(id, revision, settings.defaultProvider(), selected.toString(), instructions, null, skipped.toString(), null);
    }

    @Override
    public List<ReviewSummaryResp> reports(long id) {
        return reviews.history(id);
    }

    private ReviewDO row(long id) {
        return Optional.ofNullable(reviews.selectById(id)).orElseThrow(() -> new IllegalArgumentException("报告不存在"));
    }

    @Override
    public ReviewResp report(long id) {
        var r = row(id);
        return new ReviewResp(
                r.getId(), r.getProjectId(), r.getRevision(), r.getModel(), r.getPatch(), r.getStatus(),
                r.getReport(), r.getCreatedAt(), r.getProvider(), r.getDone(), r.getTotal(), r.getTokens(),
                r.getScore(), r.getSkipped(), r.getParameters(), r.getRetryOf(), r.getFinishedAt(),
                r.getCoverage(), r.getDeletedAt(), issues.byReview(id));
    }

    @Override
    public ProgressResp progress(long id) {
        return Optional.ofNullable(reviews.progress(id)).orElseThrow(() -> new IllegalArgumentException("报告不存在"));
    }

    @Override
    public boolean cancel(long id) {
        reviewer.cancel(id);
        return true;
    }

    @Override
    public long retry(long id) {
        var r = row(id);
        if (r.getProvider() == null) {
            throw new IllegalArgumentException("旧报告请从提交页重新发起");
        }
        return reviewer.submit(r.getProjectId(), r.getRevision(), r.getProvider(),
                r.getPatch(), r.getInstructions(), null, r.getSkipped(), id);
    }

    @Override
    public List<IssueResp> issues(long id) {
        return issues.byProject(id);
    }

    @Override
    public int resolve(long id, String state) {
        IssueState next;
        try {
            next = IssueState.valueOf(state);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("问题状态无效");
        }
        return issues.update(Wrappers.<IssueDO>lambdaUpdate().eq(IssueDO::getId, id).set(IssueDO::getState, next));
    }

    @Override
    public String sharedReport(long id, long task) {
        return Optional.ofNullable(reviews.selectOne(Wrappers.<ReviewDO>lambdaQuery()
                        .select(ReviewDO::getReport).eq(ReviewDO::getProjectId, id)
                        .eq(ReviewDO::getId, task).eq(ReviewDO::getStatus, ReviewStatus.SUCCESS)))
                .map(ReviewDO::getReport).orElseThrow(() -> new IllegalArgumentException("报告不存在"));
    }

    @Override
    public long hook(long id, byte[] body, String signature, String token) throws Exception {
        var secret = settings.webhookSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("Webhook 未启用");
        }
        var key = secret.getBytes(StandardCharsets.UTF_8);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, mac.getAlgorithm()));
        String expected = "sha256=" + HexFormat.of().formatHex(mac.doFinal(body));
        boolean github = MessageDigest.isEqual(expected.getBytes(), signature.getBytes());
        if (!github && !MessageDigest.isEqual(key, token.getBytes())) {
            throw new IllegalArgumentException("验证失败");
        }
        var payload = new ObjectMapper().readTree(body);
        String base = payload.at(github ? "/pull_request/base/ref" : "/object_attributes/target_branch").asString("");
        String head = payload.at(github ? "/pull_request/head/sha" : "/object_attributes/last_commit/id").asString("");
        if (!head.matches("[0-9a-f]{40}") || base.isBlank()) {
            throw new IllegalArgumentException("仅支持 PR/MR");
        }
        Path dir = projects.path(id);
        git.run(dir, "fetch", "origin");
        if (!git.branches(dir).contains("origin/" + base)) {
            throw new IllegalArgumentException("目标分支不存在");
        }
        String from = git.run(dir, "merge-base", "refs/remotes/origin/" + base, head).trim();
        String patch = git.patch(dir, head, from);
        var config = settings;
        return reviewer.submit(id, from + ".." + head, config.defaultProvider(), patch,
                config.instructions(), id + ":" + from + ":" + head, "", null);
    }
}
