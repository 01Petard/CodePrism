/*
[INPUT]: ReviewDO
[OUTPUT]: ReviewMapper
[POS]: MyBatis-Plus 持久化与查询投影
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.codeprism.model.entity.ReviewDO;
import com.codeprism.model.response.ProgressResp;
import com.codeprism.model.response.ReviewSummaryResp;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ReviewMapper extends BaseMapper<ReviewDO> {
    @Select(value = """
            INSERT INTO review(project_id,revision,model,provider,patch,instructions,total,status,event,skipped,parameters,retry_of)
            SELECT id,#{revision},#{model},#{provider},#{patch},#{instructions},#{total},#{status},
                   #{event},#{skipped},#{parameters},#{retryOf}
            FROM project WHERE id=#{projectId} AND deleted_at IS NULL FOR SHARE
            ON CONFLICT(event) DO NOTHING RETURNING id
            """, affectData = true)
    Long enqueue(ReviewDO task);

    @Select("""
            SELECT id,revision,model,status,created_at,score,done,total,tokens
            FROM review WHERE project_id=#{projectId} AND deleted_at IS NULL ORDER BY id DESC
            """)
    List<ReviewSummaryResp> history(long projectId);

    @Select("SELECT status,done,total FROM review WHERE id=#{id} AND deleted_at IS NULL")
    ProgressResp progress(long id);
}
