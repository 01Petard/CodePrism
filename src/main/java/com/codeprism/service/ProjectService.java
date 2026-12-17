/*
[INPUT]: 控制器与内部调用参数
[OUTPUT]: 提供仓库接入、版本浏览及项目维护
[POS]: 业务服务契约
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.service;

import com.codeprism.model.entity.ProjectDO;
import com.codeprism.model.request.PreferencesReq;
import com.codeprism.model.response.HistoryResp;
import com.codeprism.model.response.ProjectInfoResp;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * 提供仓库接入、版本浏览及项目维护。
 */
public interface ProjectService {
    /**
     * 按名称列出未删除的项目。
     */
    List<ProjectDO> list();

    /**
     * 校验本地仓库或克隆远程镜像后登记项目。
     */
    long add(String path) throws IOException;

    /**
     * 验证项目可见性并解析本地仓库根目录。
     */
    Path path(long id) throws IOException;

    /**
     * 原子隐藏项目、评审与问题，存在未结束任务时回滚。
     */
    boolean delete(long id);

    /**
     * 读取分支与提交并更新访问时间。
     */
    HistoryResp history(long id, String branch, int page) throws IOException;

    /**
     * 提取仓库信息并隐藏远程地址中的凭据。
     */
    ProjectInfoResp info(long id) throws IOException;

    /**
     * 保存项目名称、描述和默认分支。
     */
    int preferences(long id, PreferencesReq req);

    /**
     * 读取所选版本之间的差异。
     */
    String diff(long id, String target, String base) throws IOException;

    /**
     * 从 origin 获取最新引用。
     */
    boolean fetch(long id) throws IOException;
}
