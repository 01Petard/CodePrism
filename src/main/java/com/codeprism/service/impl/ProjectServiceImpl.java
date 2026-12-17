/*
[INPUT]: ProjectMapper, ReviewMapper, IssueMapper, GitClient, Settings
[OUTPUT]: 提供仓库接入、版本浏览及项目维护
[POS]: 业务服务实现
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.codeprism.client.GitClient;
import com.codeprism.config.Settings;
import com.codeprism.enums.ReviewStatus;
import com.codeprism.mapper.IssueMapper;
import com.codeprism.mapper.ProjectMapper;
import com.codeprism.mapper.ReviewMapper;
import com.codeprism.model.entity.ProjectDO;
import com.codeprism.model.entity.ReviewDO;
import com.codeprism.model.request.PreferencesReq;
import com.codeprism.model.response.HistoryResp;
import com.codeprism.model.response.ProjectInfoResp;
import com.codeprism.service.ProjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProjectServiceImpl implements ProjectService {
    private final ProjectMapper projects;
    private final ReviewMapper reviews;
    private final IssueMapper issues;
    private final GitClient git;
    private final Settings settings;

    @Override
    public List<ProjectDO> list() {
        return projects.selectList(Wrappers.<ProjectDO>lambdaQuery().orderByAsc(ProjectDO::getName));
    }

    @Override
    public long add(String path) throws IOException {
        if (path.startsWith("https://") || path.startsWith("git@")) {
            if (!path.matches("(https://[a-zA-Z0-9.-]+(:[0-9]+)?/|git@[a-zA-Z0-9.-]+:)[a-zA-Z0-9_.-]+(/[a-zA-Z0-9_.-]+)+")) {
                throw new IllegalArgumentException("请输入不含凭据的 Git HTTPS 或 SSH 地址");
            }
            var parent = Files.createDirectories(Path.of(settings.workspace()).toAbsolutePath());
            var mirror = parent.resolve(UUID.nameUUIDFromBytes(path.getBytes(StandardCharsets.UTF_8)).toString());
            if (!Files.exists(mirror)) {
                git.run(parent, "clone", "--no-checkout", "--", path, mirror.toString());
            }
            long id = projects.register(path.substring(path.lastIndexOf('/') + 1), git.root(mirror.toString()).toString());
            projects.update(Wrappers.<ProjectDO>lambdaUpdate().eq(ProjectDO::getId, id)
                    .set(ProjectDO::getRemote, path).set(ProjectDO::getPreferredBranch, "origin/HEAD"));
            return id;
        }
        var dir = git.root(path);
        git.commits(dir, "HEAD", 0);
        return projects.register(dir.getFileName().toString(), dir.toString());
    }

    @Override
    public Path path(long id) throws IOException {
        ProjectDO project = projects.selectById(id);
        if (project == null) {
            throw new IllegalArgumentException("项目不存在");
        }
        return git.root(project.getPath());
    }

    @Override
    @Transactional
    public boolean delete(long id) {
        // 与任务提交的共享锁互斥，避免删除后仍写入新评审。
        if (projects.deleteById(id) == 0) {
            throw new IllegalArgumentException("项目不存在或已删除");
        }
        if (reviews.exists(Wrappers.<ReviewDO>lambdaQuery().eq(ReviewDO::getProjectId, id)
                .in(ReviewDO::getStatus, ReviewStatus.PENDING, ReviewStatus.RUNNING))) {
            throw new IllegalArgumentException("项目仍有评审任务，请先取消或等待完成");
        }
        reviews.delete(Wrappers.<ReviewDO>lambdaQuery().eq(ReviewDO::getProjectId, id));
        issues.hideByProject(id);
        return true;
    }

    @Override
    public HistoryResp history(long id, String branch, int page) throws IOException {
        var dir = path(id);
        projects.update(Wrappers.<ProjectDO>lambdaUpdate().eq(ProjectDO::getId, id)
                .set(ProjectDO::getVisited, OffsetDateTime.now()));
        return new HistoryResp(git.branches(dir), git.commits(dir, branch, page));
    }

    @Override
    public ProjectInfoResp info(long id) throws IOException {
        var project = projects.selectById(id);
        if (project == null) {
            throw new IllegalArgumentException("项目不存在");
        }
        var dir = git.root(project.getPath());
        var files = git.run(dir, "ls-tree", "-r", "--name-only", "HEAD").lines().toList();
        var languages = Map.of("java", "Java", "py", "Python", "js", "JavaScript", "ts", "TypeScript", "go", "Go", "rs", "Rust", "kt", "Kotlin");
        String language = files.stream().map(f -> f.substring(f.lastIndexOf('.') + 1))
                .filter(languages::containsKey).collect(java.util.stream.Collectors.groupingBy(languages::get, java.util.stream.Collectors.counting()))
                .entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("其他");
        var build = files.stream().filter(f -> Set.of("pom.xml", "build.gradle", "build.gradle.kts", "package.json", "go.mod").contains(f)).toList();
        String remote = git.run(dir, "remote").lines().anyMatch("origin"::equals)
                ? git.run(dir, "remote", "get-url", "origin").strip() : "";
        return new ProjectInfoResp(project.getName(), project.getDescription(), project.getPreferredBranch(),
                language, build, dir.startsWith(Path.of(settings.workspace()).toAbsolutePath().normalize()),
                remote.replaceFirst("://[^/]*@", "://").split("[?#]")[0], git.run(dir, "branch", "--show-current").strip());
    }

    @Override
    public int preferences(long id, PreferencesReq req) {
        if (req.name().isBlank()) {
            throw new IllegalArgumentException("项目名不能为空");
        }
        return projects.update(Wrappers.<ProjectDO>lambdaUpdate().eq(ProjectDO::getId, id)
                .set(ProjectDO::getName, req.name()).set(ProjectDO::getDescription, req.description())
                .set(ProjectDO::getPreferredBranch, req.branch()));
    }

    @Override
    public String diff(long id, String target, String base) throws IOException {
        return git.patch(path(id), target, base);
    }

    @Override
    public boolean fetch(long id) throws IOException {
        git.run(path(id), "fetch", "origin");
        return true;
    }
}
