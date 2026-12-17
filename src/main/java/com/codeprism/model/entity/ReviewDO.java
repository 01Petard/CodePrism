/*
[INPUT]: review 表
[OUTPUT]: ReviewDO
[POS]: MyBatis-Plus 实体，按删除时间过滤
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.codeprism.enums.ReviewStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("review")
public class ReviewDO {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String revision;
    private String model;
    private String patch;
    private ReviewStatus status;
    private String report;
    private OffsetDateTime createdAt;
    private String provider;
    private String instructions;
    private Integer done;
    private Integer total;
    private Integer tokens;
    private Integer score;
    private String event;
    private String skipped;
    private String parameters;
    private Long retryOf;
    private OffsetDateTime finishedAt;
    private String failedPatch;
    private String coverage;

    @TableLogic(value = "null", delval = "now()")
    private OffsetDateTime deletedAt;
}
