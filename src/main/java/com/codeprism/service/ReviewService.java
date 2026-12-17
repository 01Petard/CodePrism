/*
[INPUT]: 控制器与内部调用参数
[OUTPUT]: 提供评审提交、进度查询和问题跟踪
[POS]: 业务服务契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.service;

import com.codeprism.model.request.RunReq;
import com.codeprism.model.response.IssueResp;
import com.codeprism.model.response.ProgressResp;
import com.codeprism.model.response.ReviewResp;
import com.codeprism.model.response.ReviewSummaryResp;

import java.io.IOException;
import java.util.List;

/**
 * 提供评审提交、进度查询和问题跟踪。
 */
public interface ReviewService {
    /**
     * 核对差异快照，组装评审上下文并提交异步任务。
     */
    long start(long id, RunReq req) throws IOException;

    /**
     * 按提交评审的时间倒序列出可见任务。
     */
    List<ReviewSummaryResp> reports(long id);

    /**
     * 返回评审详情与问题，排除内部指令和重试快照。
     */
    ReviewResp report(long id);

    /**
     * 查询可见任务的执行状态与分片进度。
     */
    ProgressResp progress(long id);

    /**
     * 取消排队或执行中的任务。
     */
    boolean cancel(long id);

    /**
     * 使用原评审指令重新评审完整的已选差异快照。
     */
    long retry(long id);

    /**
     * 查询项目下未删除的评审问题。
     */
    List<IssueResp> issues(long id);

    /**
     * 校验并更新问题状态。
     */
    int resolve(long id, String state);

    /**
     * 按项目范围读取成功评审的共享报告。
     */
    String sharedReport(long id, long task);

    /**
     * 验证 Webhook 签名并按提交范围去重发起评审。
     */
    long hook(long id, byte[] body, String signature, String token) throws Exception;
}
