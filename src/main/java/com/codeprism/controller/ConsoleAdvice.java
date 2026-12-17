/*
[INPUT]: 控制台参数与文件访问异常
[OUTPUT]: 统一的参数和文件访问错误响应。
[POS]: Spring MVC 请求层
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.io.IOException;

@ControllerAdvice
public class ConsoleAdvice {

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<String> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(e.getMessage());
    }

    @ExceptionHandler(IOException.class)
    ResponseEntity<String> missing() {
        return ResponseEntity.badRequest().body("无法访问目录，请检查路径和权限");
    }
}
