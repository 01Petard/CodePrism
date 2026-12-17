/*
[INPUT]: 项目、评审与问题表
[OUTPUT]: 工作台聚合查询
[POS]: 跨表只读投影
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.mapper;

import com.codeprism.model.request.DashboardPageReq;
import org.apache.ibatis.annotations.Param;
import com.codeprism.model.response.PendingIssueResp;
import com.codeprism.model.response.ProjectSummaryResp;
import com.codeprism.model.response.RecentReviewResp;
import com.codeprism.model.response.StatsResp;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DashboardMapper {
    @Select("""
            SELECT count(*) AS reviews, count(*) FILTER (WHERE created_at>=current_date) AS today,
            coalesce(sum(tokens),0) AS tokens,
            (SELECT count(*) FROM issue WHERE deleted_at IS NULL AND state IN ('OPEN','CONFIRMED')) AS pending,
            (SELECT count(*) FROM issue WHERE deleted_at IS NULL AND state IN ('OPEN','CONFIRMED') AND severity IN ('HIGH','CRITICAL')) AS high
            FROM review WHERE deleted_at IS NULL
            """)
    StatsResp stats();

    String PROJECTS = """
            FROM project p WHERE p.deleted_at IS NULL
              AND strpos(lower(concat_ws(' ',p.name,p.description)),lower(#{q.keyword})) > 0
            """;
    String ISSUES = """
            FROM issue i JOIN review r ON r.id=i.review_id JOIN project p ON p.id=r.project_id
            WHERE i.deleted_at IS NULL AND r.deleted_at IS NULL AND p.deleted_at IS NULL
              AND i.state IN ('OPEN','CONFIRMED')
              AND strpos(lower(concat_ws(' ',i.title,p.name,i.file,i.severity,'#'||r.id,
                  CASE i.severity WHEN 'HIGH' THEN '高风险' WHEN 'MEDIUM' THEN '中风险'
                  WHEN 'LOW' THEN '低风险' WHEN 'CRITICAL' THEN '严重' ELSE '提示' END)),lower(#{q.keyword})) > 0
            """;
    String REVIEWS = """
            FROM review r JOIN project p ON p.id=r.project_id
            WHERE r.deleted_at IS NULL AND p.deleted_at IS NULL
              AND (CAST(#{projectId} AS bigint) IS NULL OR r.project_id=#{projectId})
              AND strpos(lower(concat_ws(' ','#'||r.id,r.revision,r.model,r.status,
                  CASE r.status WHEN 'SUCCESS' THEN '评审完成' WHEN 'FAILED' THEN '评审失败'
                  WHEN 'RUNNING' THEN '评审中' WHEN 'PENDING' THEN '排队中'
                  WHEN 'CANCELLED' THEN '已取消' WHEN 'PARTIAL' THEN '部分完成' END)),lower(#{q.keyword})) > 0
            """;
    String PAGE = " LIMIT #{q.pageSize} OFFSET ((CAST(#{q.pageIndex} AS bigint) - 1) * #{q.pageSize})";

    @Select("SELECT count(*) " + PROJECTS)
    long countProjects(@Param("q") DashboardPageReq query);

    String PROJECT_ROWS = "SELECT p.id,p.name,p.visited,p.description,max(r.created_at) AS last_review,count(r.id) AS reviews "
            + "FROM (SELECT p.* " + PROJECTS + ") p LEFT JOIN review r ON r.project_id=p.id AND r.deleted_at IS NULL "
            + "GROUP BY p.id,p.name,p.visited,p.description ORDER BY last_review DESC NULLS LAST,p.visited DESC,p.id DESC";

    @Select(PROJECT_ROWS)
    List<ProjectSummaryResp> allProjects(@Param("q") DashboardPageReq query);

    @Select(PROJECT_ROWS + PAGE)
    List<ProjectSummaryResp> projects(@Param("q") DashboardPageReq query);

    @Select("SELECT count(*) " + ISSUES)
    long countIssues(@Param("q") DashboardPageReq query);

    @Select("SELECT i.id,i.title,i.severity,i.review_id,i.file,r.project_id,p.name " + ISSUES
            + "ORDER BY CASE i.severity WHEN 'CRITICAL' THEN 1 WHEN 'HIGH' THEN 2 WHEN 'MEDIUM' THEN 3 ELSE 4 END,i.id DESC" + PAGE)
    List<PendingIssueResp> issues(@Param("q") DashboardPageReq query);

    @Select("SELECT count(*) " + REVIEWS)
    long countReviews(@Param("projectId") long projectId, @Param("q") DashboardPageReq query);

    @Select("SELECT r.id,r.project_id,p.name,r.status,r.model,r.score,r.created_at,r.revision " + REVIEWS
            + "ORDER BY (r.status IN ('RUNNING','PENDING')) DESC,r.id DESC" + PAGE)
    List<RecentReviewResp> recent(@Param("projectId") Long projectId, @Param("q") DashboardPageReq query);
}
