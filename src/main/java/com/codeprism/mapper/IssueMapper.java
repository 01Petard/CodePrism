/*
[INPUT]: IssueDO
[OUTPUT]: IssueMapper
[POS]: MyBatis-Plus 持久化与查询投影
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.codeprism.model.entity.IssueDO;
import com.codeprism.model.response.IssueResp;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface IssueMapper extends BaseMapper<IssueDO> {
    @Update("""
            UPDATE issue SET deleted_at=now() WHERE deleted_at IS NULL
            AND review_id IN (SELECT id FROM review WHERE project_id=#{projectId})
            """)
    int hideByProject(long projectId);

    @Select("""
            SELECT i.* FROM issue i JOIN review r ON i.review_id=r.id
            WHERE r.project_id=#{projectId} AND i.deleted_at IS NULL AND r.deleted_at IS NULL ORDER BY i.id DESC
            """)
    List<IssueResp> byProject(long projectId);

    @Select("SELECT * FROM issue WHERE review_id=#{reviewId} AND deleted_at IS NULL ORDER BY id")
    List<IssueResp> byReview(long reviewId);
}
