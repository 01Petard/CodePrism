/*
[INPUT]: DashboardService, ProjectService
[OUTPUT]: 首页和工作台数据接口。
[POS]: Spring MVC 请求层
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.controller;

import com.codeprism.model.request.DashboardPageReq;
import com.codeprism.model.response.DashboardResp;
import com.codeprism.model.response.DashboardPageResp;
import com.codeprism.model.response.ProjectSummaryResp;
import com.codeprism.model.response.PendingIssueResp;
import com.codeprism.model.response.RecentReviewResp;
import com.codeprism.model.response.StatsResp;
import com.codeprism.service.DashboardService;
import com.codeprism.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
@Tag(name = "工作台")
@Schema(description = "工作台控制器")
public class DashboardController {
    private final DashboardService service;
    private final ProjectService projects;

    DashboardController(DashboardService service, ProjectService projects) {
        this.service = service;
        this.projects = projects;
    }

    @Operation(summary = "加载工作台")
    @ApiResponse(responseCode = "200", description = "工作台 HTML 页面")
    @GetMapping("/")
    String index(Model model) {
        model.addAttribute("projects", projects.list());
        return "index";
    }

    @Operation(summary = "汇总工作台数据")
    @GetMapping("/overview")
    @ResponseBody
    DashboardResp overview() {
        return service.overview();
    }

    @Operation(summary = "汇总工作台指标")
    @GetMapping("/overview/stats")
    @ResponseBody
    StatsResp stats() {
        return service.stats();
    }

    @Operation(summary = "按最近评审时间分页搜索项目")
    @GetMapping("/overview/projects")
    @ResponseBody
    DashboardPageResp<ProjectSummaryResp> projects(DashboardPageReq query) {
        return service.projects(query);
    }

    @Operation(summary = "分页搜索指定项目的评审记录")
    @GetMapping("/overview/projects/{projectId}/reviews")
    @ResponseBody
    DashboardPageResp<RecentReviewResp> reviews(@PathVariable long projectId, DashboardPageReq query) {
        return service.reviews(projectId, query);
    }

    @Operation(summary = "按风险优先级分页搜索待处理问题")
    @GetMapping("/overview/issues")
    @ResponseBody
    DashboardPageResp<PendingIssueResp> issues(DashboardPageReq query) {
        return service.issues(query);
    }
}
