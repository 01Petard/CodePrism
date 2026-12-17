/*
[INPUT]: Spring Boot 和本地配置路径
[OUTPUT]: 本地 Web 控制台
[POS]: 根包启动与组件扫描入口
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class CodePrism {
    public static void main(String[] args) {
        var app = new SpringApplication(CodePrism.class);
        app.setDefaultProperties(java.util.Map.of("spring.config.additional-location",
                "optional:file:./src/main/resources/application.yml"));
        app.run(args);
    }
}
