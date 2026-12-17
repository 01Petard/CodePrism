/*
[INPUT]: ProjectService
[OUTPUT]: 项目和 Git 浏览接口。
[POS]: Spring MVC 请求层
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.controller;

import com.codeprism.model.request.PreferencesReq;
import com.codeprism.model.response.HistoryResp;
import com.codeprism.model.response.ProjectInfoResp;
import com.codeprism.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.io.IOException;

@Controller
@Tag(name = "项目")
@Schema(description = "项目控制器")
public class ProjectController {
    private final ProjectService service;

    ProjectController(ProjectService service) {
        this.service = service;
    }

    @Operation(summary = "接入仓库")
    @ApiResponse(responseCode = "200", description = "项目标识")
    @PostMapping("/projects")
    @ResponseBody
    long add(@RequestParam String path) throws IOException {
        return service.add(path);
    }

    @Operation(summary = "逻辑删除项目及关联数据")
    @ApiResponse(responseCode = "200", description = "项目已隐藏")
    @PostMapping("/projects/{id}/delete")
    @ResponseBody
    public boolean delete(@PathVariable long id) {
        return service.delete(id);
    }

    @Operation(summary = "查询分支与提交")
    @GetMapping("/projects/{id}")
    @ResponseBody
    HistoryResp history(@PathVariable long id, @RequestParam(defaultValue = "HEAD") String branch, @RequestParam(defaultValue = "0") int page)
            throws IOException {
        return service.history(id, branch, page);
    }

    @Operation(summary = "查看项目详情")
    @GetMapping("/projects/{id}/info")
    @ResponseBody
    ProjectInfoResp info(@PathVariable long id) throws IOException {
        return service.info(id);
    }

    @Operation(summary = "保存项目偏好")
    @ApiResponse(responseCode = "200", description = "更新行数")
    @PostMapping("/projects/{id}/info")
    @ResponseBody
    int preferences(@PathVariable long id, @RequestBody PreferencesReq req) {
        return service.preferences(id, req);
    }

    @Operation(summary = "查看版本差异")
    @ApiResponse(responseCode = "200", description = "统一格式的 Git 补丁")
    @GetMapping("/projects/{id}/diff")
    @ResponseBody
    String diff(@PathVariable long id, @RequestParam String target, @RequestParam String base) throws IOException {
        return service.diff(id, target, base);
    }

    @Operation(summary = "同步远程仓库")
    @ApiResponse(responseCode = "200", description = "远程引用已同步")
    @PostMapping("/projects/{id}/fetch")
    @ResponseBody
    boolean fetch(@PathVariable long id) throws IOException {
        return service.fetch(id);
    }
}
