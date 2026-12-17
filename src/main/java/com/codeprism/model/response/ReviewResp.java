/*
[INPUT]: 接口字段
[OUTPUT]: 评审详情
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import com.codeprism.enums.ReviewStatus;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "评审详情")
public record ReviewResp(
        @Schema(description = "标识") Long id,
        @Schema(description = "项目标识") @JsonProperty("project_id") Long projectId,
        @Schema(description = "版本范围") String revision,
        @Schema(description = "模型名") String model,
        @Schema(description = "差异快照") String patch,
        @Schema(description = "任务状态") ReviewStatus status,
        @Schema(description = "评审报告") String report,
        @Schema(description = "创建时间") @JsonProperty("created_at") OffsetDateTime createdAt,
        @Schema(description = "模型服务") String provider,
        @Schema(description = "已完成分片") Integer done,
        @Schema(description = "总分片") Integer total,
        @Schema(description = "用量") Integer tokens,
        @Schema(description = "评分") Integer score,
        @Schema(description = "跳过的文件") String skipped,
        @Schema(description = "模型参数") String parameters,
        @Schema(description = "原任务标识") @JsonProperty("retry_of") Long retryOf,
        @Schema(description = "完成时间") @JsonProperty("finished_at") OffsetDateTime finishedAt,
        @Schema(description = "覆盖范围") String coverage,
        @Schema(description = "删除时间") @JsonProperty("deleted_at") OffsetDateTime deletedAt,
        @Schema(description = "问题列表") List<IssueResp> issues
) {
}
