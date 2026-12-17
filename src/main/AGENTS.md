# src/main

> L2 | Parent: [AGENTS.md](../../AGENTS.md)

Java 根包为 `java/com/codeprism`。

- CodePrism.java 启动应用并加载本地配置。
- config/WebConfig.java 注册配置属性、页面解析器和请求过滤器。
- config/Settings.java 选择模型并合并内置提示词与规则。
- config/Access.java 校验管理员和受限读者权限。
- controller/DashboardController.java 返回首页和工作台数据。
- controller/ProjectController.java 接收项目和 Git 浏览请求。
- controller/ReviewController.java 提供任务、报告、问题、Webhook 与 SSE 接口。
- controller/MarkdownController.java 在本机渲染 Markdown，转义 HTML 并禁用图片。
- controller/ConsoleAdvice.java 统一转换参数和文件访问异常。
- service/DashboardService.java 定义工作台汇总接口。
- service/ProjectService.java 定义项目和版本浏览接口。
- service/ReviewService.java 定义任务、报告和问题接口。
- service/impl/DashboardServiceImpl.java 汇总统计与近期活动。
- service/impl/ProjectServiceImpl.java 登记仓库并事务性逻辑删除项目。
- service/impl/ReviewServiceImpl.java 校验快照与签名，提交任务并读取报告。
- service/impl/Reviewer.java 按变更集评审，超长差异分批取证后统一评分。
- client/GitClient.java 隔离本地 Git 进程并限制补丁大小。
- mapper/ProjectMapper.java 按有效路径注册项目。
- mapper/DashboardMapper.java 查询跨表统计及项目、评审和问题分页。
- mapper/ReviewMapper.java 锁定有效项目并按事件去重写入任务。
- mapper/IssueMapper.java 查询问题并按项目批量隐藏。
- enums/ReviewStatus.java 定义任务状态及活跃状态判断。
- enums/Severity.java 定义问题风险等级。
- enums/IssueState.java 定义问题处理状态。
- model/entity/ProjectDO.java 映射项目表。
- model/entity/ReviewDO.java 映射评审快照和执行结果。
- model/entity/IssueDO.java 映射问题及处理状态。
- model/request/DashboardPageReq.java 校验工作台搜索关键词与分页参数。
- model/response/DashboardPageResp.java 返回匹配总数及当前页数据。
- model/request/PreferencesReq.java 接收项目偏好。
- model/request/RunReq.java 接收评审快照和选项。
- model/response/CommitResp.java 返回提交摘要。
- model/response/DashboardResp.java 返回工作台。
- model/response/HistoryResp.java 返回分支和提交历史。
- model/response/IssueResp.java 返回评审问题。
- model/response/PendingIssueResp.java 返回待处理问题。
- model/response/ProgressResp.java 返回评审进度。
- model/response/ProjectInfoResp.java 返回仓库详情。
- model/response/ProjectSummaryResp.java 返回项目摘要。
- model/response/RecentReviewResp.java 返回最近评审。
- model/response/ReviewResp.java 返回评审详情。
- model/response/ReviewSummaryResp.java 返回评审历史。
- model/response/StatsResp.java 返回评审统计。

资源根目录为 `resources`。

- db/migration/V1__init.sql 建立项目和评审表。
- db/migration/V2__workspace.sql 保存任务进度和问题。
- db/migration/V3__project.sql 保存项目偏好。
- db/migration/V4__coverage.sql 记录覆盖范围和重试来源。
- db/migration/V5__soft_delete.sql 为项目、评审和问题添加删除时间。
- db/schema.sql 定义与 V5 一致的空库全量表结构。
- application.yml 提供本地连接与凭据。构建时排除该文件。
- application.example.yml 提供不含真实凭据的配置示例。
- prompts/review-evidence.st 约束分批取证结果。
- prompts/review-verdict.st 约束整体结论与跨文件复核。
- prompts/review-system.st 定义评审身份和 JSON 输出格式。
- prompts/review-rules.st 定义通用与后端评审规则。
- templates/index.html 渲染工作台主页和项目控制台。
- static/favicon.svg 提供标签页图标。
- static/report.js 渲染结论、问题索引和文档变更预览。
- static/report.css 定义风险等级、问题卡片与 Markdown 样式。
- static/dashboard.js 展示项目和问题，按需展开项目内的评审记录，独立搜索和分页。
- static/app.js 展示项目与任务、确认删除、提供可筛选的差异文件树和拖拽分栏，通过 SSE 订阅任务。
- static/style.css 定义工作台布局与配色。

[PROTOCOL]: Update this header on change, then check AGENTS.md
