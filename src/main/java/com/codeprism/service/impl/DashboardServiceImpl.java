/*
[INPUT]: DashboardMapper
[OUTPUT]: 汇总工作台项目和评审活动
[POS]: 业务服务实现
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.service.impl;

import com.codeprism.mapper.DashboardMapper;
import com.codeprism.model.request.DashboardPageReq;
import com.codeprism.model.response.DashboardResp;
import com.codeprism.model.response.DashboardPageResp;
import com.codeprism.model.response.ProjectSummaryResp;
import com.codeprism.model.response.PendingIssueResp;
import com.codeprism.model.response.RecentReviewResp;
import com.codeprism.model.response.StatsResp;
import com.codeprism.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {
    private final DashboardMapper mapper;

    private static final int ISSUE_LIMIT = 12;
    private static final int REVIEW_LIMIT = 15;

    @Override
    public DashboardResp overview() {
        return new DashboardResp(mapper.allProjects(new DashboardPageReq("", null, null)), mapper.stats(),
                mapper.issues(new DashboardPageReq("", 1, ISSUE_LIMIT)),
                mapper.recent(null, new DashboardPageReq("", 1, REVIEW_LIMIT)));
    }

    @Override
    public StatsResp stats() {
        return mapper.stats();
    }

    @Override
    public DashboardPageResp<ProjectSummaryResp> projects(DashboardPageReq query) {
        return new DashboardPageResp<>(mapper.countProjects(query), mapper.projects(query));
    }

    @Override
    public DashboardPageResp<RecentReviewResp> reviews(long projectId, DashboardPageReq query) {
        return new DashboardPageResp<>(mapper.countReviews(projectId, query), mapper.recent(projectId, query));
    }

    @Override
    public DashboardPageResp<PendingIssueResp> issues(DashboardPageReq query) {
        return new DashboardPageResp<>(mapper.countIssues(query), mapper.issues(query));
    }
}
