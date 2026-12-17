/*
[INPUT]: 接口字段
[OUTPUT]: 评审问题
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import com.codeprism.enums.IssueState;
import com.codeprism.enums.Severity;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "评审问题")
public record IssueResp(
        @Schema(description = "标识") Long id,
        @Schema(description = "评审标识") @JsonProperty("review_id") Long reviewId,
        @Schema(description = "风险等级") Severity severity,
        @Schema(description = "问题分类") String category,
        @Schema(description = "相对路径") String file,
        @Schema(description = "新文件行号") Integer line,
        @Schema(description = "问题标题") String title,
        @Schema(description = "说明") String description,
        @Schema(description = "修复建议") String suggestion,
        @Schema(description = "处理状态") IssueState state,
        @Schema(description = "删除时间") @JsonProperty("deleted_at") OffsetDateTime deletedAt
) {
}
