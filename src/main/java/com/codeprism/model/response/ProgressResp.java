/*
[INPUT]: 接口字段
[OUTPUT]: 评审进度
[POS]: 控制台数据契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.response;

import com.codeprism.enums.ReviewStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "评审进度")
public record ProgressResp(
        @Schema(description = "任务状态") ReviewStatus status,
        @Schema(description = "已完成分片") Integer done,
        @Schema(description = "总分片") Integer total
) {
}
