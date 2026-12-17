/*
[INPUT]: 数据库枚举名称
[OUTPUT]: 问题处理状态
[POS]: 持久化与接口共享的取值
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.enums;

public enum IssueState {
    OPEN, CONFIRMED, FIXED, IGNORED, FALSE_POSITIVE
}
