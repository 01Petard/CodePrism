/*
[INPUT]: 项目表
[OUTPUT]: 按路径注册有效项目，允许重新接入已删除路径
[POS]: 项目持久化
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.codeprism.model.entity.ProjectDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ProjectMapper extends BaseMapper<ProjectDO> {
    @Select(value = """
            INSERT INTO project(name, path) VALUES(#{name}, #{path})
            ON CONFLICT(path) WHERE deleted_at IS NULL DO UPDATE SET name = excluded.name RETURNING id
            """, affectData = true)
    long register(String name, String path);
}
