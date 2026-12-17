/*
[INPUT]: application.yml 访问令牌及仓库范围。
[OUTPUT]: 区分本机管理员和受限的仓库报告读者。
[POS]: 为团队读取报告提供按项目隔离的认证入口。
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@ConfigurationProperties("access")
record Access(String adminToken, Map<String, List<Long>> readers) {
    boolean allowed(HttpServletRequest req) {
        if (req.getRequestURI().matches("/hooks/[0-9]+") && HttpMethod.POST.matches(req.getMethod())) {
            return true;
        }
        if (adminToken == null || adminToken.isBlank()) {
            return true;
        }
        String auth = req.getHeader(HttpHeaders.AUTHORIZATION);
        if (auth == null || !auth.startsWith("Basic ")) {
            return false;
        }
        try {
            String[] parts = new String(Base64.getDecoder().decode(auth.substring("Basic ".length())), StandardCharsets.UTF_8).split(":", 2);
            if (parts.length != 2 || parts[1].isBlank()) {
                return false;
            }
            if (parts[0].equals("admin")) {
                return MessageDigest.isEqual(adminToken.getBytes(StandardCharsets.UTF_8),
                        parts[1].getBytes(StandardCharsets.UTF_8));
            }
            if (!parts[0].equals("reader") || !HttpMethod.GET.matches(req.getMethod()) || readers == null) {
                return false;
            }
            var scope = readers.get(parts[1]);
            if (scope == null) {
                return false;
            }
            String uri = req.getRequestURI();
            return scope.stream().anyMatch(id -> uri.matches("/shared/" + id + "(/[0-9]+)?"));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    @Override
    public String toString() {
        return "Access";
    }
}
