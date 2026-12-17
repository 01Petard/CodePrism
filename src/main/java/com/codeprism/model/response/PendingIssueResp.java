/*
[INPUT]: 接口字段
[OUTPUT]: 待处理问题
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import com.codeprism.enums.Severity;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "待处理问题")
public record PendingIssueResp(
        @Schema(description = "标识") Long id,
        @Schema(description = "问题标题") String title,
        @Schema(description = "风险等级") Severity severity,
        @Schema(description = "评审标识") @JsonProperty("review_id") Long reviewId,
        @Schema(description = "相对路径") String file,
        @Schema(description = "项目标识") @JsonProperty("project_id") Long projectId,
        @Schema(description = "项目名") String name
) {
}
