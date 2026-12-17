/*
[INPUT]: 接口字段
[OUTPUT]: 项目摘要
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "项目摘要")
public record ProjectSummaryResp(
        @Schema(description = "标识") Long id,
        @Schema(description = "项目名") String name,
        @Schema(description = "访问时间") OffsetDateTime visited,
        @Schema(description = "说明") String description,
        @Schema(description = "最近评审时间") @JsonProperty("last_review") OffsetDateTime lastReview,
        @Schema(description = "评审次数") long reviews
) {
}
