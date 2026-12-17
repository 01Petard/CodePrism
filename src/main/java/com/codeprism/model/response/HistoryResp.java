/*
[INPUT]: 接口字段
[OUTPUT]: 分支和提交历史
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "分支和提交历史")
public record HistoryResp(
        @Schema(description = "分支列表") List<String> branches,
        @Schema(description = "提交记录") List<CommitResp> commits
) {
}
