/*
[INPUT]: 接口字段
[OUTPUT]: 工作台
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "工作台")
public record DashboardResp(
        @Schema(description = "项目列表") List<ProjectSummaryResp> projects,
        @Schema(description = "汇总统计") StatsResp stats,
        @Schema(description = "问题列表") List<PendingIssueResp> issues,
        @Schema(description = "最近评审") List<RecentReviewResp> recent
) {
}
