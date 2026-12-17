/*
[INPUT]: 接口字段
[OUTPUT]: 仓库详情
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "仓库详情")
public record ProjectInfoResp(
        @Schema(description = "项目名") String name,
        @Schema(description = "说明") String description,
        @Schema(description = "默认分支") @JsonProperty("preferred_branch") String preferredBranch,
        @Schema(description = "主要语言") String language,
        @Schema(description = "构建文件") List<String> build,
        @Schema(description = "是否托管") boolean managed,
        @Schema(description = "远程地址") String remote,
        @Schema(description = "当前分支") String branch
) {
}
