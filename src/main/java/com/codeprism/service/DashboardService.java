/*
[INPUT]: 控制器与内部调用参数
[OUTPUT]: 汇总工作台项目和评审活动
[POS]: 业务服务契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.service;

import com.codeprism.model.request.DashboardPageReq;
import com.codeprism.model.response.DashboardResp;
import com.codeprism.model.response.DashboardPageResp;
import com.codeprism.model.response.ProjectSummaryResp;
import com.codeprism.model.response.PendingIssueResp;
import com.codeprism.model.response.RecentReviewResp;
import com.codeprism.model.response.StatsResp;

/**
 * 汇总工作台项目和评审活动。
 */
public interface DashboardService {
    /**
     * 汇总有效项目、评审统计、近期任务和待处理问题。
     */
    DashboardResp overview();

    /**
     * 汇总工作台指标。
     */
    StatsResp stats();

    /**
     * 按最近评审时间分页搜索项目。
     */
    DashboardPageResp<ProjectSummaryResp> projects(DashboardPageReq query);

    /**
     * 分页搜索指定项目的评审记录。
     */
    DashboardPageResp<RecentReviewResp> reviews(long projectId, DashboardPageReq query);

    /**
     * 按风险优先级分页搜索待处理问题。
     */
    DashboardPageResp<PendingIssueResp> issues(DashboardPageReq query);
}
