/*
[INPUT]: 数据库枚举名称
[OUTPUT]: 问题风险等级
[POS]: 持久化与接口共享的取值
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.enums;

public enum Severity {
    CRITICAL, HIGH, MEDIUM, LOW, INFO
}
