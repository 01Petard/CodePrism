/*
[INPUT]: ReviewService
[OUTPUT]: 任务、进度流、报告、问题与 Webhook 接口。
[POS]: Spring MVC 请求层
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.controller;

import com.codeprism.model.request.RunReq;
import com.codeprism.model.response.IssueResp;
import com.codeprism.model.response.ReviewResp;
import com.codeprism.model.response.ReviewSummaryResp;
import com.codeprism.service.ReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

@Controller
@Tag(name = "评审")
@Schema(description = "评审控制器")
public class ReviewController {
    private static final Duration STREAM_TIMEOUT = Duration.ofMinutes(10);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(800);
    private final ReviewService service;

    ReviewController(ReviewService service) {
        this.service = service;
    }

    @Operation(summary = "提交代码评审")
    @ApiResponse(responseCode = "200", description = "评审任务标识")
    @PostMapping("/projects/{id}/reviews")
    @ResponseBody
    long start(@PathVariable long id, @RequestBody RunReq req) throws IOException {
        return service.start(id, req);
    }

    @Operation(summary = "查询评审历史")
    @GetMapping("/projects/{id}/reviews")
    @ResponseBody
    List<ReviewSummaryResp> reports(@PathVariable long id) {
        return service.reports(id);
    }

    @Operation(summary = "读取评审报告")
    @GetMapping("/reviews/{id}")
    @ResponseBody
    ReviewResp report(@PathVariable long id) {
        return service.report(id);
    }

    @Operation(summary = "订阅评审进度")
    @ApiResponse(responseCode = "200", description = "评审进度事件流")
    @GetMapping("/reviews/{id}/events")
    @ResponseBody
    SseEmitter events(@PathVariable long id) {
        var emitter = new SseEmitter(STREAM_TIMEOUT.toMillis());
        Thread.startVirtualThread(() -> {
            try {
                while (true) {
                    var state = service.progress(id);
                    emitter.send(state);
                    if (!state.status().active()) {
                        break;
                    }
                    Thread.sleep(POLL_INTERVAL);
                }
                emitter.complete();
            } catch (Exception e) {
                emitter.complete();
            }
        });
        return emitter;
    }

    @Operation(summary = "取消评审")
    @ApiResponse(responseCode = "200", description = "取消请求已处理")
    @PostMapping("/reviews/{id}/cancel")
    @ResponseBody
    boolean cancel(@PathVariable long id) {
        return service.cancel(id);
    }

    @Operation(summary = "重试评审")
    @ApiResponse(responseCode = "200", description = "重试任务标识")
    @PostMapping("/reviews/{id}/retry")
    @ResponseBody
    long retry(@PathVariable long id) {
        return service.retry(id);
    }

    @Operation(summary = "查询项目问题")
    @GetMapping("/projects/{id}/issues")
    @ResponseBody
    List<IssueResp> issues(@PathVariable long id) {
        return service.issues(id);
    }

    @Operation(summary = "更新问题状态")
    @ApiResponse(responseCode = "200", description = "更新行数")
    @PostMapping("/issues/{id}")
    @ResponseBody
    int resolve(@PathVariable long id, @RequestParam String state) {
        return service.resolve(id, state);
    }

    @Operation(summary = "读取共享报告")
    @ApiResponse(responseCode = "200", description = "Markdown 评审报告")
    @GetMapping("/shared/{id}/{task}")
    @ResponseBody
    String sharedReport(@PathVariable long id, @PathVariable long task) {
        return service.sharedReport(id, task);
    }

    @Operation(summary = "接收评审事件")
    @ApiResponse(responseCode = "200", description = "新建或复用的任务标识")
    @PostMapping("/hooks/{id}")
    @ResponseBody
    long hook(@PathVariable long id, @RequestBody byte[] body,
              @RequestHeader(value = "X-Hub-Signature-256", defaultValue = "") String signature,
              @RequestHeader(value = "X-Gitlab-Token", defaultValue = "") String token) throws Exception {
        return service.hook(id, body, signature, token);
    }

    @Operation(summary = "查询共享记录")
    @GetMapping("/shared/{id}")
    @ResponseBody
    List<ReviewSummaryResp> shared(@PathVariable long id) {
        return service.reports(id);
    }
}
