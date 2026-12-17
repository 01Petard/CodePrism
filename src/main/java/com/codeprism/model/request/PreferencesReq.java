/*
[INPUT]: 接口字段
[OUTPUT]: 项目偏好
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "项目偏好")
public record PreferencesReq(
        @Schema(description = "项目名") String name,
        @Schema(description = "说明") String description,
        @Schema(description = "当前分支") String branch
) {
}
