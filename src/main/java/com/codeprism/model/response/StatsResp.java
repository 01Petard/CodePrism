/*
[INPUT]: 接口字段
[OUTPUT]: 评审统计
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "评审统计")
public record StatsResp(
        @Schema(description = "评审次数") long reviews,
        @Schema(description = "今日评审") long today,
        @Schema(description = "用量") long tokens,
        @Schema(description = "待处理问题") long pending,
        @Schema(description = "高风险问题") long high
) {
}
