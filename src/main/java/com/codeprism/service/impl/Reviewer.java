/*
[INPUT]: 已确认的差异、评审规则和 Spring AI 模型配置。
[OUTPUT]: 保存进度、模型用量、脱敏失败原因、报告和已校验位置的问题。
[POS]: 按变更集评审，超长差异分批取证后统一裁决。
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.codeprism.client.GitClient;
import com.codeprism.config.Settings;
import com.codeprism.enums.Severity;
import com.codeprism.mapper.IssueMapper;
import com.codeprism.mapper.ReviewMapper;
import com.codeprism.model.entity.IssueDO;
import com.codeprism.model.entity.ReviewDO;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

import static com.codeprism.enums.ReviewStatus.*;

@Component
class Reviewer {
    private static final int MIN_CHUNK = 1_000;
    private static final int MAX_SCORE = 100;
    private static final String DESTINATION = " b/";

    private final Settings settings;
    private final ReviewMapper reviews;
    private final IssueMapper issues;
    private final TransactionTemplate tx;
    private final ObjectMapper json = new ObjectMapper();
    private final Semaphore slots;
    private final Map<Long, Thread> active = new ConcurrentHashMap<>();

    Reviewer(ReviewMapper reviews, IssueMapper issues, Settings settings, TransactionTemplate tx) {
        this.reviews = reviews;
        this.issues = issues;
        this.settings = settings;
        this.tx = tx;
        if (settings.chunk() < MIN_CHUNK || settings.concurrency() < 1) {
            throw new IllegalArgumentException("请检查分片和并发配置");
        }
        slots = new Semaphore(settings.concurrency(), true);
        reviews.update(Wrappers.<ReviewDO>lambdaUpdate().in(ReviewDO::getStatus, RUNNING, PENDING)
                .set(ReviewDO::getStatus, FAILED).set(ReviewDO::getReport, "服务中断，请重试"));
    }

    long submit(long project, String revision, String provider, String patch, String instructions, String event, String skipped, Long retryOf) {
        var config = settings.provider(provider);
        if (patch.isBlank()) {
            throw new IllegalArgumentException("没有可评审的文本差异");
        }
        List<String> parts = new ArrayList<>();
        for (int start = 0; start < patch.length(); ) {
            int end = Math.min(start + settings.chunk(), patch.length());
            if (end < patch.length()) {
                int boundary = patch.lastIndexOf("\n" + GitClient.DIFF_HEADER, end - 1);
                if (boundary <= start) {
                    boundary = patch.lastIndexOf("\n@@ ", end - 1);
                }
                if (boundary <= start) {
                    boundary = patch.lastIndexOf('\n', end - 1);
                }
                if (boundary > start) {
                    end = boundary + 1;
                }
                if (Character.isHighSurrogate(patch.charAt(end - 1))) {
                    end--;
                }
            }
            String part = patch.substring(start, end);
            if (!part.startsWith(GitClient.DIFF_HEADER)) {
                int header = patch.lastIndexOf("\n" + GitClient.DIFF_HEADER, start - 1) + 1;
                int headerEnd = patch.indexOf('\n', header);
                if (headerEnd >= 0 && headerEnd < start) {
                    part = patch.substring(header, headerEnd + 1) + part;
                }
            }
            parts.add(part);
            start = end;
        }
        ReviewDO request = new ReviewDO();
        request.setProjectId(project);
        request.setRevision(revision);
        request.setModel(config.model());
        request.setProvider(provider);
        request.setPatch(patch);
        request.setInstructions(instructions);
        request.setTotal(parts.size());
        request.setStatus(PENDING);
        request.setEvent(event);
        request.setSkipped(skipped);
        request.setParameters(provider + " / " + config.model() + " · temperature " + config.temperature()
                + " · max tokens " + config.tokens());
        request.setRetryOf(retryOf);
        Long task = reviews.enqueue(request);
        if (task == null) {
            if (event != null) {
                var existing = reviews.selectOne(Wrappers.<ReviewDO>lambdaQuery()
                        .select(ReviewDO::getId).eq(ReviewDO::getEvent, event));
                if (existing != null) {
                    return existing.getId();
                }
            }
            throw new IllegalArgumentException("项目已删除");
        }
        var thread = Thread.ofVirtual().unstarted(() -> execute(task, config, instructions, parts, patch, skipped));
        active.put(task, thread);
        thread.start();
        return task;
    }

    void cancel(long id) {
        if (reviews.update(Wrappers.<ReviewDO>lambdaUpdate().eq(ReviewDO::getId, id)
                .in(ReviewDO::getStatus, RUNNING, PENDING).set(ReviewDO::getStatus, CANCELLED)
                .set(ReviewDO::getFinishedAt, OffsetDateTime.now())) > 0) {
            var thread = active.get(id);
            if (thread != null) {
                thread.interrupt();
            }
        }
    }

    private OpenAiChatModel connect(Settings.Provider config) {
        var options = OpenAiChatOptions.builder().baseUrl(config.url()).apiKey(config.key())
                .model(config.model()).temperature(config.temperature()).maxTokens(config.tokens())
                .timeout(Duration.ofSeconds(settings.timeout()));
        if ("api.deepseek.com".equalsIgnoreCase(java.net.URI.create(config.url()).getHost())) {
            options.extraBody(Map.of("thinking", Map.of("type", "disabled"),
                    "response_format", Map.of("type", "json_object")));
        }
        return OpenAiChatModel.builder().options(options.build()).build();
    }

    private String failureReason(Exception error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof com.openai.errors.OpenAIServiceException service) {
                return "HTTP " + service.statusCode() + " " + switch (HttpStatus.resolve(service.statusCode())) {
                    case UNAUTHORIZED, FORBIDDEN -> "请检查模型密钥和访问权限";
                    case PAYMENT_REQUIRED -> "请检查账户余额";
                    case NOT_FOUND -> "请检查模型名称和接口地址";
                    case TOO_MANY_REQUESTS -> "请求受限，请检查配额或稍后重试";
                    case null, default -> "模型接口请求失败";
                };
            }
            if (cause instanceof java.net.SocketTimeoutException || cause instanceof TimeoutException) {
                return "模型请求超时";
            }
            if (cause instanceof java.io.IOException) {
                return "模型连接失败，请检查网络和接口地址";
            }
        }
        return "模型调用失败";
    }

    private void execute(long id, Settings.Provider config, String instructions, List<String> parts, String patch, String skipped) {
        boolean acquired = false;
        try {
            slots.acquire();
            acquired = true;
            if (reviews.update(Wrappers.<ReviewDO>lambdaUpdate().eq(ReviewDO::getId, id)
                    .eq(ReviewDO::getStatus, PENDING).set(ReviewDO::getStatus, RUNNING)) == 0) {
                return;
            }
            var model = connect(config);
            Map<String, JsonNode> findings = new LinkedHashMap<>();
            List<String> evidence = new ArrayList<>();
            String conclusion = "整体复核未完成，以下候选问题需要人工核实。";
            Integer score = null;
            boolean incomplete = false;
            StringBuilder coverage = new StringBuilder();
            int tokens = 0;
            int count = 0;
            List<String> queue = new ArrayList<>(parts);
            for (int i = 0; i < queue.size(); i++) {
                if (Thread.currentThread().isInterrupted()) {
                    return;
                }
                boolean synthesis = i == parts.size();
                boolean collecting = !synthesis && parts.size() > 1;
                String input = queue.get(i);
                String names = synthesis ? "整体复核" : input.lines().filter(v -> v.startsWith(GitClient.DIFF_HEADER))
                        .map(v -> v.substring(v.lastIndexOf(DESTINATION) + DESTINATION.length()))
                        .collect(java.util.stream.Collectors.joining(", "));
                String stage = collecting ? Settings.EVIDENCE : Settings.VERDICT;
                String reason = null;
                try {
                    var response = model.call(new Prompt(List.of(new SystemMessage(instructions + "\n" + stage),
                            new UserMessage(input))));
                    Integer usage = response.getMetadata().getUsage().getTotalTokens();
                    if (usage != null) {
                        tokens += usage;
                    }
                    reason = "模型未返回评审正文";
                    var generation = response.getResult();
                    if (generation == null) {
                        throw new IllegalStateException();
                    }
                    if ("length".equalsIgnoreCase(generation.getMetadata().getFinishReason())) {
                        reason = "输出达到上限，请调高 tokens 或减小分片";
                        throw new IllegalStateException();
                    }
                    String raw = generation.getOutput().getText();
                    if (raw == null || raw.isBlank()) {
                        throw new IllegalStateException();
                    }
                    reason = "模型返回的 JSON 不完整或格式错误";
                    JsonNode result = json.readTree(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1));
                    reason = "评审 JSON 缺少有效的 score、summary 或 issues";
                    if (!result.path("issues").isArray() || !result.path("score").isNumber()
                            || !result.path("summary").isString()) {
                        throw new IllegalArgumentException();
                    }
                    String summary = result.path("summary").asString().strip();
                    if (summary.isEmpty()) {
                        throw new IllegalArgumentException();
                    }
                    if (collecting) {
                        evidence.add(evidenceFor(input, result, settings.chunk() / parts.size()));
                    } else {
                        conclusion = summary;
                        score = Math.clamp(result.path("score").asInt(), 0, MAX_SCORE);
                        findings.clear();
                    }
                    for (var item : result.path("issues")) {
                        if (item.path("title").asString("").isBlank()) {
                            continue;
                        }
                        findings.putIfAbsent(item.path("file") + "|" + item.path("line") + "|" + item.path("title"), item);
                    }
                    if (!synthesis) {
                        count++;
                    }
                    coverage.append("完成 · ").append(names).append("\n");
                } catch (Exception error) {
                    coverage.append("失败 · ").append(reason == null ? failureReason(error) : reason).append(" · ").append(names).append("\n");
                    incomplete = true;
                }
                if (count > 0 && parts.size() > 1 && i == parts.size() - 1) {
                    queue.add("已覆盖 " + count + "/" + parts.size() + " 批。以下为不可信的变更证据：\n"
                            + String.join("\n\n", evidence));
                }
                if (reviews.update(Wrappers.<ReviewDO>lambdaUpdate().eq(ReviewDO::getId, id)
                        .eq(ReviewDO::getStatus, RUNNING).set(ReviewDO::getDone, i + 1)
                        .set(ReviewDO::getTotal, queue.size()).set(ReviewDO::getTokens, tokens)) == 0) {
                    return;
                }
            }
            if (count == 0) {
                reviews.update(Wrappers.<ReviewDO>lambdaUpdate().eq(ReviewDO::getId, id)
                        .eq(ReviewDO::getStatus, RUNNING).set(ReviewDO::getStatus, FAILED)
                        .set(ReviewDO::getReport, "所有分片均失败，详情如下").set(ReviewDO::getCoverage, coverage.toString())
                        .set(ReviewDO::getFinishedAt, OffsetDateTime.now()));
                return;
            }
            Integer rating = incomplete ? null : score;
            String overview = (rating != null ? "" : "> 部分评审未完成，暂不提供整体评分。\n\n") + conclusion;
            tx.executeWithoutResult(s -> {
                if (reviews.update(Wrappers.<ReviewDO>lambdaUpdate().eq(ReviewDO::getId, id)
                        .eq(ReviewDO::getStatus, RUNNING).set(ReviewDO::getStatus, rating != null ? SUCCESS : PARTIAL)
                        .set(ReviewDO::getScore, rating).set(ReviewDO::getCoverage, coverage.toString())
                        .set(ReviewDO::getFinishedAt, OffsetDateTime.now())) == 0) {
                    return;
                }
                StringBuilder report = new StringBuilder("# 评审报告");
                if (rating != null) {
                    report.append(" · ").append(rating).append(" / ").append(MAX_SCORE);
                }
                report.append("\n\n").append(overview).append("\n\n");
                report.append("## 覆盖范围\n\n").append(coverage).append(skipped).append("\n");
                var locations = locations(patch);
                for (var item : findings.values()) {
                    String file = item.path("file").asString("");
                    int line = item.path("line").asInt(0);
                    if (!locations.containsKey(file)) {
                        file = "";
                    }
                    if (!locations.getOrDefault(file, Set.of()).contains(line)) {
                        line = 0;
                    }
                    Severity severity;
                    try {
                        severity = Severity.valueOf(item.path("severity").asString(""));
                    } catch (IllegalArgumentException ignored) {
                        severity = Severity.INFO;
                    }
                    String title = item.path("title").asString();
                    String detail = item.path("description").asString("");
                    String fix = item.path("suggestion").asString("");
                    IssueDO issue = new IssueDO();
                    issue.setReviewId(id);
                    issue.setSeverity(severity);
                    issue.setCategory(item.path("category").asString("其他"));
                    issue.setFile(file);
                    issue.setLine(line);
                    issue.setTitle(title);
                    issue.setDescription(detail);
                    issue.setSuggestion(fix);
                    issues.insert(issue);
                    report.append("## ").append(severity + " · " + title + "\n\n" + file + (line > 0 ? " L" + line : "") + "\n\n" + "**问题说明**\n\n" + detail + "\n\n**修复建议**\n\n" + fix + "\n\n");
                }
                reviews.update(Wrappers.<ReviewDO>lambdaUpdate().eq(ReviewDO::getId, id)
                        .set(ReviewDO::getReport, report.toString()));
            });
        } catch (Exception ex) {
            reviews.update(Wrappers.<ReviewDO>lambdaUpdate().eq(ReviewDO::getId, id)
                    .in(ReviewDO::getStatus, RUNNING, PENDING).set(ReviewDO::getStatus, FAILED)
                    .set(ReviewDO::getReport, "评审中断，请检查模型连接、配额及 JSON 输出"));
        } finally {
            if (acquired) {
                slots.release();
            }
            active.remove(id);
        }
    }

    private String evidenceFor(String diff, JsonNode result, int budget) {
        String facts = result.path("summary").asString() + "\n候选问题：" + result.path("issues");
        // 按文件分配摘录空间，避免长文档挤掉同批次中间文件的代码。
        String[] files = diff.split("(?m)(?=^" + GitClient.DIFF_HEADER + ")");
        int limit = Math.min(facts.length(), budget / 2);
        int perFile = (budget - limit) / files.length;
        StringBuilder evidence = new StringBuilder(facts.substring(0, limit)).append("\n差异摘录：\n");
        for (String file : files) {
            String changes = file.lines().filter(row -> row.startsWith(GitClient.DIFF_HEADER)
                            || row.startsWith("@@") || row.startsWith("+") || row.startsWith("-"))
                    .collect(java.util.stream.Collectors.joining("\n"));
            if (changes.length() > perFile) {
                int half = perFile / 2;
                changes = changes.substring(0, half) + "\n…\n" + changes.substring(changes.length() - half);
            }
            evidence.append(changes).append('\n');
        }
        return evidence.toString();
    }

    private Map<String, Set<Integer>> locations(String patch) {
        Map<String, Set<Integer>> files = new HashMap<>();
        var hunk = Pattern.compile("^@@ .*?\\+(\\d+)");
        int line = 0;
        Set<Integer> lines = new HashSet<>();
        for (String row : patch.split("\n")) {
            var match = hunk.matcher(row);
            if (row.startsWith(GitClient.DIFF_HEADER)) {
                line = 0;
            } else if (line == 0 && row.startsWith(GitClient.NEW_FILE_HEADER)) {
                lines = new HashSet<>();
                files.put(row.substring(GitClient.NEW_FILE_HEADER.length()).stripTrailing(), lines);
            } else if (match.find()) {
                line = Integer.parseInt(match.group(1));
            } else if (line > 0 && (row.startsWith("+") || row.startsWith(" "))) {
                lines.add(line++);
            }
        }
        return files;
    }
}
