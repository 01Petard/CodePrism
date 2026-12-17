/*
[INPUT]: 接口字段
[OUTPUT]: 评审请求
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.request;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "评审请求")
public record RunReq(
        @Schema(description = "目标版本") String target,
        @Schema(description = "比较基准") String base,
        @Schema(description = "差异快照") String patch,
        @Schema(description = "选中文件序号") List<Integer> files,
        @Schema(description = "深度评审") boolean deep,
        @Schema(description = "附带项目规范") boolean guidelines
) {
}
