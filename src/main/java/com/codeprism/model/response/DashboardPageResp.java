/*
[INPUT]: 已筛选的记录及总数。
[OUTPUT]: 工作台列表页。
[POS]: 前端根据总数计算页数。
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "工作台分页结果")
public record DashboardPageResp<T>(
        @Schema(description = "匹配总数") long total,
        @Schema(description = "当前页数据") List<T> records) {
}
