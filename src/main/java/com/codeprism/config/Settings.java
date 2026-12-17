/*
[INPUT]: prism 配置及类路径 prompts 下的评审模板。
[OUTPUT]: 模型连接、模板和运行限制。
[POS]: 仅在服务端绑定访问凭据。
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.config;

import org.jetbrains.annotations.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties("prism")
public record Settings(int concurrency, int timeout, int chunk, String workspace, String webhookSecret,
                       List<Provider> models) {
    public static final String EVIDENCE = template("review-evidence.st");
    public static final String VERDICT = template("review-verdict.st");
    private static final String SYSTEM = template("review-system.st");
    private static final String RULES = template("review-rules.st");

    private static String template(String name) {
        try {
            return new org.springframework.core.io.ClassPathResource("prompts/" + name)
                    .getContentAsString(java.nio.charset.StandardCharsets.UTF_8).strip();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("无法读取评审模板 " + name, e);
        }
    }

    public String defaultProvider() {
        return models.stream().filter(Provider::ready).map(Provider::name).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("系统未配置可用模型"));
    }

    public String instructions() {
        return SYSTEM + "\n" + RULES;
    }

    public Provider provider(String name) {
        return models.stream().filter(p -> p.name().equals(name) && p.ready()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("请在 application.yml 配置该模型密钥"));
    }

    @NotNull
    @Override
    public String toString() {
        return "CodePrism settings";
    }

    public record Provider(String name, String url, String model, String key, double temperature, int tokens) {
        boolean ready() {
            return key != null && !key.isBlank();
        }

        @NotNull
        @Override
        public String toString() {
            return name;
        }
    }
}
