/*
[INPUT]: project 表
[OUTPUT]: ProjectDO
[POS]: MyBatis-Plus 实体，按删除时间过滤
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@TableName("project")
public class ProjectDO {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String path;
    private String description;
    private String preferredBranch;
    private String remote;
    private OffsetDateTime visited;

    @TableLogic(value = "null", delval = "now()")
    private OffsetDateTime deletedAt;
}
