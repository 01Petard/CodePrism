/*
[INPUT]: 访问策略、Servlet 请求与 Thymeleaf 模板。
[OUTPUT]: 本机请求过滤器与页面视图解析器。
[POS]: Web 层配置和配置属性注册入口。
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({Settings.class, Access.class})
class WebConfig {
    @Bean
    ThymeleafViewResolver templates() {
        var templates = new ClassLoaderTemplateResolver();
        templates.setPrefix("templates/");
        templates.setSuffix(".html");
        templates.setCharacterEncoding(StandardCharsets.UTF_8.name());
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(templates);
        var views = new ThymeleafViewResolver();
        views.setTemplateEngine(engine);
        views.setCharacterEncoding(StandardCharsets.UTF_8.name());
        views.setOrder(1);
        return views;
    }

    @Bean
    OncePerRequestFilter localOnly(Access access) {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                    throws IOException, ServletException {
                String host = req.getHeader(HttpHeaders.HOST);
                String origin = req.getHeader(HttpHeaders.ORIGIN);
                if (host == null || !host.matches("(127[.]0[.]0[.]1|localhost)(:[0-9]+)?")
                        || (origin != null && !origin.equals("http://" + host))
                        || (HttpMethod.POST.matches(req.getMethod()) && !req.getRequestURI().startsWith("/hooks/") && !"1".equals(req.getHeader("X-Prism")))) {
                    res.sendError(HttpServletResponse.SC_FORBIDDEN);
                    return;
                }
                if (!access.allowed(req)) {
                    res.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=CodePrism");
                    res.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                    return;
                }
                res.setHeader("Content-Security-Policy", "default-src 'self'; frame-ancestors 'none'; base-uri 'none'");
                res.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
                chain.doFilter(req, res);
            }
        };
    }
}
