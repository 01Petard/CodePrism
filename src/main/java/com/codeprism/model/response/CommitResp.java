/*
[INPUT]: 接口字段
[OUTPUT]: 提交摘要
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "提交摘要")
public record CommitResp(
        @Schema(description = "提交哈希") String sha,
        @Schema(description = "作者") String author,
        @Schema(description = "提交日期") String date,
        @Schema(description = "提交标题") String subject
) {
}
