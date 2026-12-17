/*
[INPUT]: 接口字段
[OUTPUT]: 评审历史
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import com.codeprism.enums.ReviewStatus;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "评审历史")
public record ReviewSummaryResp(
        @Schema(description = "标识") Long id,
        @Schema(description = "版本范围") String revision,
        @Schema(description = "模型名") String model,
        @Schema(description = "任务状态") ReviewStatus status,
        @Schema(description = "创建时间") @JsonProperty("created_at") OffsetDateTime createdAt,
        @Schema(description = "评分") Integer score,
        @Schema(description = "已完成分片") Integer done,
        @Schema(description = "总分片") Integer total,
        @Schema(description = "用量") Integer tokens
) {
}
