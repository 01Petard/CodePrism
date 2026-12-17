/*
[INPUT]: issue 表
[OUTPUT]: IssueDO
[POS]: MyBatis-Plus 实体，按删除时间过滤
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.codeprism.enums.IssueState;
import com.codeprism.enums.Severity;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("issue")
public class IssueDO {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long reviewId;
    private Severity severity;
    private String category;
    private String file;
    private Integer line;
    private String title;
    private String description;
    private String suggestion;
    private IssueState state;

    @TableLogic(value = "null", delval = "now()")
    private OffsetDateTime deletedAt;
}
