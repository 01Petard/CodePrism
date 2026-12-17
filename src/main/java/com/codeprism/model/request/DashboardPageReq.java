/*
[INPUT]: 工作台查询字符串。
[OUTPUT]: 搜索关键词、页码和每页条数。
[POS]: 三类工作台列表共享的分页约束。
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "工作台分页搜索")
public record DashboardPageReq(
        @Schema(description = "关键词") String keyword,
        @Schema(description = "页码，从 1 开始") Integer pageIndex,
        @Schema(description = "每页条数，最多 100 条") Integer pageSize) {
    public DashboardPageReq {
        keyword = keyword == null ? "" : keyword.strip();
        pageIndex = pageIndex == null ? 1 : pageIndex;
        pageSize = pageSize == null ? 10 : pageSize;
        if (pageIndex < 1 || pageSize < 1 || pageSize > 100) {
            throw new IllegalArgumentException("页码需大于零，每页显示 1 至 100 条");
        }
    }
}
