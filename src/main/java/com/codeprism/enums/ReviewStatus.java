/*
[INPUT]: 数据库枚举名称
[OUTPUT]: 评审任务状态
[POS]: 持久化与接口共享的取值
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.enums;

public enum ReviewStatus {
    PENDING, RUNNING, SUCCESS, PARTIAL, FAILED, CANCELLED;

    public boolean active() {
        return this == PENDING || this == RUNNING;
    }
}
