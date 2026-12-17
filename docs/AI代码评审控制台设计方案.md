# CodePrism · AI 代码评审控制台设计方案

**设计基线**OpenAI Code Review · `538fe42` · 2026-12-17

**目标项目**CodePrism · 面向个人开发者和小型团队的 Web 评审工作台

第一版要让开发者在提交前完成一次自查。选择本地仓库，预览暂存区或工作区的修改，勾选文件并发起评审。模型给出建议后，开发者能直接在对应的差异行核实问题，修改代码，再次评审。

第 1 章记录现有项目的实现。第 2～10 章描述CodePrism 控制台的方案，代码和界面均为设计示例。CodePrism 的实际启动步骤见[项目 README](../README.md)。

## 1. 现有项目的技术栈与工作原理

### 1.1 已有能力

| 技术领域    | 实际技术                         | 在项目中的用途                                    |
|---------|------------------------------|--------------------------------------------|
| 语言与构建   | JDK 25、Maven 3、Maven Shade   | 编译两个模块，将 SDK 及运行依赖打成可执行 JAR                |
| 服务端     | Spring Boot 4.1.1、Spring MVC | 提供分页目录和报告详情的只读 JSON API                    |
| 数据库     | PostgreSQL 17、Flyway         | 初始化并维护评审报告表                                |
| 数据访问    | JDBC、Spring JdbcClient       | CLI 直接写库，服务端查询并导入旧报告                       |
| Git     | Git CLI、JGit                 | 原生 Git 读取差异，JGit 克隆、提交及推送报告                |
| AI      | ChatGLM `glm-4-flash`        | 根据提示词和提交差异生成 Markdown                      |
| HTTP    | HttpURLConnection            | 调用模型、微信令牌接口和模板消息接口                         |
| JSON    | Fastjson2、Jackson            | Fastjson2 处理模型与微信报文，Jackson 支持签名库和服务端 JSON |
| 请求签名与缓存 | java-jwt、Guava Cache         | 生成并缓存模型访问令牌                                |
| 日志      | SLF4J                        | 记录评审和服务运行情况                                |
| 通知      | 微信公众号模板消息                    | 发送项目、分支、作者、提交说明和报告链接                       |
| 自动化     | GitHub Actions               | 工作流在指定分支的推送或 PR 事件中执行评审                    |
| 部署      | Docker Compose               | 启动本地 PostgreSQL 并持久化数据                     |
| 集成验证    | Python 标准库                   | 创建临时 Git 仓库，模拟模型及微信接口，验证数据库和 API           |
| 用户入口    | 命令行、JSON API                 | CLI 执行评审，报告服务提供查询，当前无独立网页                  |

### 1.2 从提交到报告

`openai-code-review-sdk` 是一次性任务。它在进程当前目录执行 Git 命令，先取最新提交哈希，再比较该提交与第一父提交。模型直接生成包含评分、代码目的、优点、问题、修改建议和代码示例的 Markdown。

`openai-code-review-test` 沿用原示例模块名，目前承担报告服务职责。服务启动时运行 Flyway，可按配置导入已有 Git 日志仓库中的 `YYYY-MM-DD/*.md`。相同来源和路径只导入一次。

```mermaid
flowchart TD
    Local["本地命令行"] --> SDK["评审 SDK"]
    CI["GitHub Actions"] --> SDK
    SDK --> Diff["Git CLI 获取最新提交差异"]
    Diff --> Prompt["组合提示词和补丁"]
    Prompt --> Model["ChatGLM"]
    Model --> Report["Markdown 评审报告"]
    Report --> Mode{"设置了 REVIEW_JDBC_URL？"}
    Mode -->|是| PG[("PostgreSQL")]
    Mode -->|否| Log["JGit 推送到日志仓库"]
    PG --> Query["Spring Boot 报告服务"]
    Query --> API["只读 JSON API"]
    PG -->|可选| WX["微信模板通知"]
    Log --> WX
```

**图 1 现有评审流程。** 数据库模式下，SDK 直接连接 PostgreSQL。服务端提供报告链接对应的查询接口。

| 入口                                       | 当前行为                                 |
|------------------------------------------|--------------------------------------|
| 在被评审仓库运行 SDK                             | 比较 `HEAD^` 与 `HEAD`，要求父提交存在          |
| `GET /api/reviews?limit=20`              | 按 ID 倒序查目录，下一页用 `before` 传入上页最后一个 ID |
| `GET /api/reviews/{id}`                  | 返回元数据和 `markdown` 正文                 |
| `python3 docs/local-smoke.py --postgres` | 用模拟外部接口和临时 PostgreSQL 验证两种发布路径       |

### 1.3 新项目可复用的经验

现有项目展示了 Git 差异读取、模型 API 调用、Prompt 组织、模板方法编排、GitHub Actions 集成、报告存储与通知。新项目重点补齐任意提交选择、工作区评审、可视化差异、行内定位、异步任务和可配置模型。

当前 `review_report` 表保存整篇报告。第 6 章的七表结构面向新项目。若在原工程上演进，须通过新的 Flyway 迁移保留旧报告及其原始 ID，并允许没有历史任务信息的记录继续查询。

## 2. 新控制台的技术选型

建议采用模块化单体。一个 Maven 工程运行一个 Spring Boot 进程，连接一个 PostgreSQL 数据库。第一版 Java 直接运行在本机，便于读取本地 Git 工作区。页面由后端渲染，局部交互使用轻量 JavaScript。

| 领域     | 建议技术                     | 主要用途与采用时机                  |
|--------|--------------------------|----------------------------|
| Java   | JDK 25 LTS               | 业务代码、record、虚拟线程           |
| Web    | Spring Boot 4、Spring MVC | 页面路由、片段响应、JSON API、SSE     |
| 模板     | Thymeleaf                | 布局、项目列表、任务和报告页面            |
| 局部刷新   | HTMX                     | 切换分支、筛选、分页、提交表单            |
| 局部状态   | Alpine.js                | 按需实现弹窗、折叠、抽屉和选择状态          |
| 样式     | Tailwind CSS、Lucide      | 设计主题、布局与统一图标               |
| 代码展示   | Diff2Html、Highlight.js   | 统一或分栏差异视图及语法高亮             |
| 报告展示   | markdown-it              | 渲染报告正文，关闭原始 HTML，限制链接协议    |
| 数据库    | PostgreSQL 17+           | 关系数据、任务状态、JSONB 配置快照       |
| ORM    | MyBatis-Plus             | 常规 CRUD、分页及批量查询            |
| 迁移     | Flyway                   | 表结构演进和索引维护                 |
| Git    | Git CLI                  | 分支、提交、差异、文件和工作区状态          |
| Git 辅助 | JGit，可选                  | 有纯 Java 操作需求时引入            |
| 模型调用   | Spring RestClient        | 先接通一种 HTTP 协议，统一处理认证、超时与错误 |
| AI 框架  | Spring AI，可选             | 多模型适配或结构化输出需求增加时评估         |
| 任务     | 虚拟线程、Semaphore           | 执行等待模型响应的任务，限制出站并发         |
| 进度     | SSE                      | 单向推送任务状态和进度                |
| 认证     | Sa-Token，按需              | 团队版的登录、仓库权限和角色             |
| 工具及缓存  | Hutool、Caffeine，按需       | 复用通用能力，缓存短期热点数据            |
| 构建与部署  | Maven、Docker Compose     | 构建 Java 应用，管理数据库及数据卷       |

立项时核对 MyBatis-Plus、Sa-Token 和 Spring AI 对选定 Spring Boot 4 小版本的支持。先用最小工程验证启动、数据库读写和模板渲染，再固定依赖版本。使用 Tailwind CSS 时将样式编译纳入构建流程，前端资源随应用打包。

### 2.1 Thymeleaf、HTMX 和 Alpine.js 如何协作

以切换分支为例，用户选择 `develop`，HTMX 请求提交列表，Java 查询该分支，Thymeleaf 返回列表片段，浏览器只替换提交区域。折叠与弹窗等局部状态交给 Alpine.js。代码分栏、拖动和行内评论使用专门的前端组件或少量
JavaScript。

```html
<select name="branch"
        hx-get="/projects/1/commits"
        hx-target="#commit-list"
        hx-trigger="change">
  <option value="main">main</option>
  <option value="develop">develop</option>
</select>
<div id="commit-list"></div>
```

示例里的项目 ID 为 `1`。实际页面通过 Thymeleaf 绑定当前项目，服务端根据项目 ID 获取已登记的仓库路径。

## 3. Git 浏览与差异获取

### 3.1 Git CLI 与 JGit

| 对比项   | Git CLI                       | JGit               |
|-------|-------------------------------|--------------------|
| 调用方式  | Java 通过 ProcessBuilder 执行 Git | 在 JVM 内调用 Java API |
| 环境依赖  | 安装系统 Git                      | 引入 Java 依赖         |
| 学习与调试 | 可先在终端复现命令                     | 需要理解对象库、引用和差异 API  |
| 兼容性   | 与本机 Git 行为一致                  | 部分功能和行为需逐项核对       |
| 差异输出  | 直接获得标准补丁                      | 通过 API 获取或格式化差异    |
| 大型仓库  | 控制进程数量和输出体积                   | 关注内存、对象遍历和资源释放     |

第一版选 Git CLI。服务端用一个 `GitClient` 负责启动进程、校验参数和解析输出。浏览其他分支时直接读取引用，避免切换开发者当前分支。

### 3.2 功能与命令对照

以下命令在目标仓库执行。`A` 和 `B` 代表实际提交哈希，`path` 代表仓库相对路径。

| 控制台功能           | Git 命令                                        |
|-----------------|-----------------------------------------------|
| 判断是否处于工作树       | `git rev-parse --is-inside-work-tree`         |
| 定位仓库根目录         | `git rev-parse --show-toplevel`               |
| 获取当前分支          | `git branch --show-current`                   |
| 本地及远程跟踪分支       | `git branch --list`、`git branch -r`           |
| 查看指定分支最近 20 次提交 | `git log develop -20 --oneline`               |
| 指定提交详情          | `git show <commit>`                           |
| 最新提交差异          | `git diff HEAD^ HEAD`                         |
| 任意两个提交的内容差异     | `git diff A B`                                |
| 功能分支自共同祖先以来的改动  | `git diff main...feature`                     |
| 未暂存改动           | `git diff`                                    |
| 已暂存改动           | `git diff --cached`                           |
| 已跟踪文件相对最近提交的净变化 | `git diff HEAD`                               |
| 未跟踪且未被忽略的文件     | `git ls-files --others --exclude-standard -z` |
| 变更文件和状态         | `git diff --name-status -z A B`               |
| 文件增删行数          | `git diff --numstat -z A B`                   |
| 查看指定版本文件        | `git show <commit>:<path>`                    |
| 获取远程地址          | `git remote get-url origin`                   |
| 更新远程跟踪记录        | `git fetch`，由用户明确触发                           |

`git diff A B` 对比两个版本最终的文件内容。`git diff main...feature` 从共同祖先比较到 `feature`，适合预览功能分支引入的修改。远程跟踪分支显示的是上次同步的结果。

### 3.3 从提交历史到 Java 对象

在终端查看字段可以使用下列命令。

```sh
git log -20 --pretty=format:"%H|%an|%ae|%at|%s"
```

示例输出中的哈希已缩写。

```text
a91c03...|张三|zhangsan@example.com|1797238000|feat: 新增用户登录
b82d16...|李四|lisi@example.com|1797237000|fix: 修复订单金额计算
```

生产解析使用 `git log -20 -z --format=%H%x00%an%x00%ae%x00%at%x00%s`。按空字符分隔，每五个字段组成一条记录，避免提交说明里的竖线影响解析。`%at` 表示作者时间，单位为秒。

```java
public record GitCommitDTO(String commitHash, String author, String email,
                           Long commitTime, String message) {}
```

### 3.4 如何读一次提交的 Diff

```mermaid
gitGraph
    commit id: "A"
    commit id: "B"
    commit id: "C"
    commit id: "D" type: HIGHLIGHT
    commit id: "E"
```

**图 2 选择历史提交 D。** 即使分支已到 E，评审 D 时仍比较 C 和 D。`git diff D^ D` 与 `git diff C D` 在图示历史中等价。字母代表实际提交 ID。

```diff
diff --git a/UserService.java b/UserService.java
--- a/UserService.java
+++ b/UserService.java
@@ -15,3 +15,6 @@
 public User getUser(Long id) {
+    if (id == null) {
+        throw new IllegalArgumentException("用户ID不能为空");
+    }
     return userMapper.selectById(id);
 }
```

`-` 表示删除，`+` 表示新增，空格开头的代码是上下文。`@@ -15,3 +15,6 @@` 表示旧文件从第 15 行开始占 3 行，新文件从第 15 行开始占 6 行。同一份补丁供 Diff2Html 展示和模型分析。

- 首次提交使用 `git diff-tree --root -p <commit>`，按空树与首个版本比较。
- 合并提交默认与第一父提交比较，并允许用户选择其他父提交。
- 工作区评审将已跟踪文件的净变化和用户选中的未跟踪文件组合成快照。对新文件按新增内容展示，避免改变开发者的暂存区。
- 重命名文件保留新旧路径。二进制文件只展示变更信息。界面说明跳过原因。

### 3.5 Java 调用 Git 的边界

下面的示例说明参数传递。调用方传入已登记的仓库路径和已解析的完整提交哈希。代码只展示小型补丁的读取流程。

```java
public String diff(Path repository, String base, String target)
        throws IOException, InterruptedException {
    ProcessBuilder builder = new ProcessBuilder(
            "git", "diff", "--no-ext-diff", "--no-textconv",
            "--no-color", base, target, "--"
    );
    builder.directory(repository.toFile());
    builder.redirectError(ProcessBuilder.Redirect.DISCARD);

    Process process = builder.start();
    try (var input = process.getInputStream()) {
        byte[] patch = input.readAllBytes();
        if (process.waitFor() != 0) {
            throw new IOException("Git 获取代码差异失败");
        }
        return new String(patch, StandardCharsets.UTF_8);
    } finally {
        if (process.isAlive()) {
            process.destroyForcibly();
        }
    }
}
```

正式实现应同时限制执行时间和输出大小。阻塞读取也要受超时控制。分开消费标准输出和错误流，保留脱敏错误摘要。校验仓库真实路径、提交对象及文件范围，使用独立参数执行命令。任务取消时释放进程和流。

Git 模块可以先提供以下接口。`GitRepositoryDTO` 描述仓库，`GitBranchDTO` 描述分支，`GitFileChangeDTO` 记录文件路径、变更类型和行数。

```java
public interface GitClient {
    GitRepositoryDTO inspect(Path repository);

    List<GitBranchDTO> branches(Path repository);

    List<GitCommitDTO> commits(Path repository, String branch, int page, int size);

    List<GitFileChangeDTO> changes(Path repository, String base, String target);

    String diff(Path repository, String base, String target);
}
```

## 4. 控制台的八个功能模块

```mermaid
flowchart LR
    Console["评审控制台"] --> Home["工作台"]
    Console --> Projects["项目管理"]
    Console --> Git["Git 浏览器"]
    Console --> Review["代码评审"]
    Console --> Issues["问题管理"]
    Console --> Reports["评审报告"]
    Console --> Models["模型管理"]
    Console --> Settings["系统设置"]
    Projects --> Local["本地与远程仓库"]
    Git --> History["分支、提交、代码差异"]
    Review --> Scope["提交、分支、工作区"]
    Review --> Tasks["任务进度、取消、重试"]
    Models --> Providers["模型供应商"]
    Models --> Rules["规则和 Prompt 模板"]
```

**图 3 控制台功能地图。** P0 表示第一版核心流程，P1 表示下一阶段增强，P2 表示团队及平台集成。

### 4.1 工作台

首页优先展示可以直接打开的最近项目、最近评审、运行中任务和待处理的高风险问题。摘要包括项目数、累计与今日评审次数、待处理问题数、高风险问题数及 Token 消耗。后续按项目和时间范围增加趋势图。

### 4.2 项目管理

| 接入方式      | 使用场景                  | 优先级 |
|-----------|-----------------------|-----|
| 本地 Git 仓库 | 在本机检查开发中的项目和未提交改动     | P0  |
| GitHub    | 通过 HTTPS 或 SSH 接入远程仓库 | P1  |
| GitLab    | 企业内部代码项目              | P1  |
| Gitee     | 扩展代码托管平台              | P2  |

下面以订单管理系统为例。

```text
项目名称    订单管理系统
项目标识    order-server
仓库路径    /Users/hzx/project/order-server
默认分支    develop
主要语言    Java
项目描述    电商订单管理服务
默认模型    DeepSeek
评审规则    Java 后端规范
```

添加项目时校验 Git 仓库，读取当前分支、默认远程地址、最新提交，结合文件扩展名及 Maven、Gradle 构建文件推断技术栈。用户可修正识别结果。

**仓库路径由 Java 服务解析。** 例如浏览器和后端都运行在 Mac 上时，可以登记 Mac 上的源码目录。若后端运行在容器里，需挂载源码目录并登记容器内路径。第一版建议后端直接运行在 Mac 上，PostgreSQL 使用 Docker。

### 4.3 Git 浏览器

借鉴 GitHub、GitLab、Fork 和 GitKraken 的浏览习惯。支持分支切换、历史分页、按作者筛选、搜索提交说明、查看提交元数据和变更统计。选中提交、两个版本、两个分支或工作区后，展示文件列表及补丁。

**界面示意 1 提交浏览与差异预览**

```text
order-server  /  develop ▾                  [搜索提交…]   [发起评审]
────────────────────────────────────────────────────────────────
提交历史                 │ feat: 新增订单取消功能
                         │ 张三 · 2026-12-16 · a81c29f
● feat: 新增订单取消     │ 12 个文件    +328    -86
│                        │
● fix: 修复金额计算      │ M  OrderService.java
│                        │ A  OrderCancelReq.java
● refactor: 订单重构     │ M  OrderMapper.java
│                        │
● feat: 新增退款接口     │ OrderService.java  ·  差异预览
                         │ -  原有代码
                         │ +  修改后的代码
```

### 4.4 AI 代码评审

| 评审方式       | 目的                | 优先级 |
|------------|-------------------|-----|
| 单次提交       | 检查某个 Commit 引入的变化 | P0  |
| 两次提交对比     | 检查一个版本区间的净变化      | P0  |
| 工作区        | 在提交前检查修改，可选择暂存区范围 | P0  |
| 指定文件       | 在已选差异中勾选部分文件      | P0  |
| 分支对比       | 合并前检查功能分支         | P1  |
| PR/MR 自动评审 | 由代码托管平台事件触发       | P2  |

**界面示意 2 发起评审**

```text
项目          order-server
评审类型      指定提交
目标提交      a81c29f
评审模型      DeepSeek
评审深度      ◉ 标准   ○ 深度
评审语言      中文

评审维度
☑ 业务逻辑     ☑ 代码规范      ☑ 性能问题       ☑ 异常处理
☑ 并发安全     ☑ 数据库与事务  ☑ 可维护性       ☑ 安全性

评审范围
☑ OrderServiceImpl.java
☑ OrderMapper.java
☐ application.yml

                                            [取消]   [开始评审]
```

在发起前展示本次将发送的文件和差异。确认范围后冻结输入，避免评审进行到一半时引用到后续编辑的内容。工作区模式默认评估开发者在提交前最关心的问题，并允许选择新文件。

### 4.5 评审任务管理

评审耗时从几秒到几分钟。提交请求后立即创建任务并返回任务 ID，后台执行，刷新页面后仍能找到任务。

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> RUNNING : 开始执行
    PENDING --> CANCELLED : 取消排队
    RUNNING --> SUCCESS : 全部完成
    RUNNING --> FAILED : 执行失败
    RUNNING --> CANCELLED : 确认取消
    FAILED --> PENDING : 重试
    SUCCESS --> [*]
    CANCELLED --> [*]
```

**图 4 任务状态。** 重试记录尝试次数和出错阶段。取消后停止调度新请求，丢弃迟到响应。失败和跳过的文件分别记录，报告标明覆盖范围。

**界面示意 3 执行进度**

```text
正在评审 order-server

✓ 获取 Git 差异
✓ 分析变更文件
✓ 过滤无关文件
✓ 构建评审上下文

正在评审 OrderServiceImpl.java
██████████████░░░░░░  70%

已完成 7 / 10 个文件     已发现 3 个问题     耗时 32 秒
                                                 [取消评审]
```

- PostgreSQL 保存任务状态、文件进度及错误摘要。按任务状态执行条件更新，避免同一任务被重复领取。
- JDK 25 虚拟线程负责等待模型响应，Semaphore 限制并发。外部模型调用在数据库事务外执行。
- Spring MVC 用 SSE 推送进度。浏览器重新连接后按任务 ID 读取最新状态，再继续订阅。
- 服务重启时识别中断任务，展示可重试状态。进度按已处理文件和总文件量计算，未确定文件数的阶段只显示阶段名。

### 4.6 问题管理

让模型输出结构化问题，再由应用生成网页和 Markdown。示例中的评分与置信度用于辅助判断，开发者应结合代码核实每条建议。

```json
{
  "score": 82,
  "summary": "订单取消流程存在重复退款风险",
  "issues": [
    {
      "severity": "HIGH",
      "category": "CONCURRENCY",
      "filePath": "src/main/java/OrderServiceImpl.java",
      "startLine": 126,
      "endLine": 138,
      "title": "重复取消订单可能导致重复退款",
      "description": "并发请求可能同时通过订单状态校验",
      "suggestion": "使用带原状态条件的原子更新，并校验更新结果",
      "confidence": 0.95
    }
  ]
}
```

| 问题等级     | 含义  | 典型例子      |
|----------|-----|-----------|
| CRITICAL | 严重  | 数据丢失、资金异常 |
| HIGH     | 高风险 | 并发错误、事务失效 |
| MEDIUM   | 中风险 | 空指针、性能退化  |
| LOW      | 低风险 | 可维护性问题    |
| INFO     | 建议  | 命名、风格     |

每条问题独立存储，处理状态包括待确认、已确认、已修复、已忽略、误报。等级表示潜在影响，状态表示开发者处理进度。

**行号定位规则。** 模型输出先校验文件路径和行范围，再匹配本次冻结的补丁。新增代码按新文件行号定位，删除代码按旧文件行号定位。需要定位删除行时，扩展输出协议以明确新旧侧。无法匹配行号时展示文件级问题，跨文件问题可挂在任务上。

### 4.7 评审报告

报告页支持 Web 交互、问题筛选、代码行内评论、Markdown 导出、历史查询及重新评审。点击问题跳转到对应文件和代码行，保留版本、模型、规则和文件覆盖情况。开发者可以先核实高风险问题，再按文件处理剩余建议。

**界面示意 4 报告与行内评论**

```text
订单取消功能评审                                   [导出 Markdown]
order-server / develop / a81c29f
────────────────────────────────────────────────────────────────
82 / 100      严重 0      高风险 1      中风险 3      建议 5
────────────────────────────────────────────────────────────────
变更文件             │ OrderServiceImpl.java
                     │
OrderServiceImpl  3  │ 125     public void cancelOrder(...) {
OrderMapper       1  │ 126   +     Order order = getById(id);
OrderReq          0  │ 127   +     refund(order);
                     │
                     │ HIGH   存在重复退款风险
                     │ 并发调用时，两个请求都可能通过校验。
                     │ [查看建议]   [标记修复]   [忽略]
```

### 4.8 模型管理、评审规则与系统设置

模型管理保存可复用配置。系统设置提供项目默认值、并发限制和通知偏好。第一版优先接通一个接口协议，再逐步适配 OpenAI、DeepSeek、通义千问、智谱 GLM、Ollama 本地模型及其他兼容接口。

| 配置项            | 示例或约束             |
|----------------|-------------------|
| 配置名称           | DeepSeek 主模型      |
| 接口协议           | OpenAI Compatible |
| Base URL、Model | 供应商地址和实际模型标识      |
| API Key        | 加密保存，页面仅显示掩码      |
| Temperature    | 0.1               |
| 最大输出 Token     | 8192              |
| 超时             | 120 秒             |
| 最大并发           | 3                 |
| 默认模型           | 是                 |

以上数值为配置示例，取值以模型实际支持能力为准。连接测试使用最小测试请求。评审任务只保存非敏感配置快照。

**Java 后端评审规则示例**

1. 禁止在循环中逐条查询数据库。
2. 避免 N+1，优先批量查询。
3. 数据库事务避免包含长耗时 HTTP 请求。
4. DTO、Req、Resp 优先使用 record。
5. 避免没有复用价值的方法拆分。
6. 日志禁止输出凭据和其他敏感信息。
7. ServiceImpl 保持业务主流程可读。
8. 优先复用项目已有组件。

支持将目标仓库的 `AGENTS.md` 作为候选评审规则。用户确认后按项目启用。组装请求时区分平台指令、经确认的规则和待审源码，源码与提交说明只作为分析材料。

## 5. AI 评审能力的演进

### 5.1 基础 Diff 评审

原项目将提示词和 Git Diff 交给模型，直接生成 Markdown。新控制台需要把结果定位到代码、按等级筛选并记录处理状态，因此优先约定结构化输出。

```mermaid
flowchart LR
    Diff["Git Diff"] --> Filter["过滤文件"]
    Filter --> Prompt["组装 Prompt"]
    Prompt --> Model["调用模型"]
    Model --> JSON["校验结构化 JSON"]
    JSON --> Store["保存评审结果"]
```

**图 5 一次基础评审。** 校验输出字段、枚举、文件范围和行号。若模型输出无法解析，任务应给出失败原因，避免把解析失败记成零问题。

### 5.2 增强代码上下文

仅看下列两行，模型很难判断取消订单的事务和退款逻辑。

```diff
- orderService.update(order);
+ orderService.cancel(order);
```

补充上下文时先取变更方法、修改前后的文件片段，再按需读取接口定义、相关实体类和配置。提交说明与项目规范帮助模型理解意图。Java 项目可用 JavaParser 获取类、方法、注解、字段和源码范围。

```mermaid
flowchart TD
    A["Git Diff"] --> E["构建评审上下文"]
    B["修改前后的完整方法"] --> E
    C["提交说明和项目规范"] --> E
    D["关联类、接口和配置"] --> E
    E --> F["控制输入 Token 预算"]
    F --> G["调用大模型"]
    G --> H["结构化问题"]
    H --> I["校验文件和行号"]
    I --> J["生成评审报告"]
```

**图 6 按需补充上下文。** 输入预算先为系统提示、规则及输出预留空间，优先保留用户选中的改动。读取关联代码时以任务对应的版本为准。

### 5.3 大型提交与跨文件评审

一次提交可能修改上百个文件。按预算拆分时，将接口、实现、调用方等相关变更尽量放在同组。模型请求分批执行，最后对跨组依赖做复核。

```mermaid
flowchart TD
    A["获取 Git Diff"] --> B["过滤二进制、构建产物和生成文件"]
    B --> C["按文件和业务关联分组"]
    C --> D["估算 Token 并分批"]
    D --> E["限制并发执行评审"]
    E --> F["跨文件业务逻辑复核"]
    F --> G["合并与去重"]
    G --> H["生成报告并标注覆盖范围"]
```

**图 7 大型提交的评审流程。** 报告列出已审查、已跳过和调用失败的文件及原因，支持只重试失败部分。

## 6. PostgreSQL 数据库设计

### 6.1 七张核心表

| 表名              | 职责       | 主要数据                       |
|-----------------|----------|----------------------------|
| `project`       | 登记项目     | 名称、标识、仓库路径、默认分支、语言、默认模型和规则 |
| `model_config`  | 保存模型配置   | 协议、地址、模型、加密凭据、超时、并发        |
| `review_rule`   | 维护评审规则   | 规则名称、Prompt 模板、版本、启用状态     |
| `review_task`   | 跟踪一次评审   | 范围、提交、配置快照、状态、进度、耗时和消耗     |
| `review_file`   | 记录文件覆盖情况 | 新旧路径、变更类型、增删行数、差异快照、处理状态   |
| `review_issue`  | 跟踪发现的问题  | 等级、类型、代码位置、建议、置信度、处理状态     |
| `review_report` | 汇总最终结果   | 任务 ID、摘要、评分、Markdown、生成时间  |

```mermaid
erDiagram
    PROJECT ||--o{ REVIEW_TASK : "发起"
    MODEL_CONFIG ||--o{ REVIEW_TASK : "提供模型"
    REVIEW_RULE ||--o{ REVIEW_TASK : "提供规则"
    REVIEW_TASK ||--o{ REVIEW_FILE : "包含"
    REVIEW_TASK ||--o{ REVIEW_ISSUE : "发现"
    REVIEW_FILE o|--o{ REVIEW_ISSUE : "定位"
    REVIEW_TASK ||--o| REVIEW_REPORT : "生成"
```

**图 8 新项目的实体关系。** 一个任务可关联多个文件和问题。问题可按文件或整个任务记录。每个任务至多生成一份最终报告，重新评审创建新任务。

### 6.2 评审任务字段草案

```text
review_task
├── id / project_id
├── model_config_id / review_rule_id
├── review_type
├── base_commit / target_commit
├── branch
├── status
├── total_files / completed_files
├── progress
├── input_tokens / output_tokens
├── started_at / finished_at
├── error_message
└── created_at
```

### 6.3 如何保证历史报告可追溯

- **提交范围**历史记录按需读取 Git。创建任务时把分支解析成完整 SHA，并固定基准和目标提交。分支继续前移时，报告仍指向当时的变更。
- **工作区快照**将用户确认的差异按文件保存。工作区没有对应提交时，目标提交可为空，报告使用快照定位。
- **配置快照**记录模型标识、评审规则正文和参数快照。需检索的文件路径、问题等级和状态用独立字段。非敏感配置快照和按需留存的模型原始输出适合 JSONB。
- **密钥**模型密钥加密保存，主密钥在数据库外通过环境变量注入。页面、错误摘要和任务快照均排除密钥。
- **一致性**将最终报告和任务完成状态放入同一个短事务。用任务 ID 约束报告唯一性。按任务批量加载文件和问题，避免逐行查询。

## 7. 整体架构与工程组织

### 7.1 模块化单体

```mermaid
flowchart TB
    Browser["浏览器控制台"]
    subgraph Web["Web 层"]
        Page["Thymeleaf 页面"]
        Fragment["HTMX 局部交互"]
        Stream["SSE 进度推送"]
    end
    subgraph App["Spring Boot 4 业务层"]
        Project["项目管理"]
        Git["Git 浏览器"]
        Task["评审任务"]
        AI["AI 评审"]
        Issue["问题与报告"]
        Config["模型配置"]
    end
    subgraph Infra["基础设施"]
        GC["GitClient"]
        AC["模型 HTTP 客户端"]
        DAO["MyBatis-Plus"]
        Pool["虚拟线程执行器"]
    end
    Browser --> Page
    Browser --> Fragment
    Stream --> Browser
    Page --> Project
    Page --> Issue
    Page --> Config
    Fragment --> Git
    Fragment --> Task
    Task --> Stream
    Project --> GC
    Git --> GC
    Task --> Pool
    Pool --> AI
    AI --> AC
    AI --> GC
    AI --> Issue
    Project --> DAO
    Config --> DAO
    Task --> DAO
    Issue --> DAO
    GC --> Repo["本地 Git 仓库"]
    AC --> LLM["大模型服务"]
    DAO --> PG[("PostgreSQL")]
```

**图 9 从 Web 控制台到 Git、模型和数据库。** 控制器接收请求，业务服务编排 Git 和模型调用，Mapper 落库。浏览器通过 SSE 接收进度，重新打开页面时从数据库恢复任务状态。

### 7.2 推荐工程目录

```text
code-review-console
├── pom.xml
├── compose.yaml
├── docs
└── src/main
    ├── java/com/example/codereview
    │   ├── Application.java
    │   ├── common
    │   │   ├── config
    │   │   ├── exception
    │   │   └── enums
    │   ├── project
    │   │   ├── controller
    │   │   ├── service
    │   │   ├── mapper
    │   │   └── model
    │   ├── git
    │   │   ├── client
    │   │   ├── service
    │   │   └── model
    │   ├── review
    │   │   ├── controller
    │   │   ├── service
    │   │   ├── executor
    │   │   ├── mapper
    │   │   └── model
    │   ├── ai
    │   │   ├── client
    │   │   ├── prompt
    │   │   └── model
    │   ├── issue
    │   └── report
    └── resources
        ├── templates
        │   ├── layout
        │   ├── dashboard
        │   ├── project
        │   ├── git
        │   ├── review
        │   ├── report
        │   └── settings
        ├── static
        │   ├── css
        │   ├── js
        │   └── images
        ├── db/migration
        └── application.yml
```

业务包按能力组织。`git` 负责仓库读取和补丁，`ai` 负责提示词及模型协议，`review` 控制执行顺序，`issue` 和 `report` 负责归档和展示结果。按实际代码创建对应目录。

## 8. Web 界面与交互设计

### 8.1 产品参考

| 产品         | 借鉴重点                |
|------------|---------------------|
| GitHub     | Commit 详情、Diff、行内评论 |
| GitLab     | Merge Request 评审流程  |
| Linear     | 导航、列表、筛选、信息密度       |
| Cursor     | AI 交互与代码修改建议        |
| SonarQube  | 质量统计与问题分类           |
| CodeRabbit | AI 评审结果和反馈交互        |
| Fork       | 提交历史与分支浏览           |
| GitKraken  | 分支关系与提交图            |
| Vercel     | 项目切换、任务状态和运行记录      |

整体采用 Linear 式紧凑导航、GitHub 式代码评审交互和 SonarQube 式问题分类。主要空间留给代码，用户可在同一页完成阅读差异、定位问题和标记处理结果。

### 8.2 导航结构

```text
CodePrism
├── 工作台
│   ├── 概览
│   └── 最近活动
├── 项目空间
│   ├── 我的项目
│   ├── Git 浏览器
│   └── 工作区变更
├── 代码评审
│   ├── 发起评审
│   ├── 评审任务
│   ├── 评审报告
│   └── 问题管理
├── AI 配置
│   ├── 模型管理
│   ├── 评审规则
│   └── Prompt 模板
└── 系统设置
```

### 8.3 阅读与操作体验

- 左侧可折叠导航，顶部切换项目和分支。切换后同步更新提交列表，清除上一个仓库的文件选择。
- 支持浅色和深色主题。中性色承载主体，蓝紫色强调主操作。新增和删除同时使用颜色、行号及正负符号。
- 代码区使用等宽字体。允许切换统一视图和左右分栏视图，窄屏优先使用统一视图。
- 问题摘要嵌入对应行，展开后展示说明与建议。快捷键切换文件和问题，保持当前阅读位置。
- 长任务持续展示进度、失败原因和重试入口。无仓库、无提交、无差异及未配置模型分别给出下一步操作。

## 9. 开发顺序与阶段验收

| 阶段         | 工作内容                                                 | 可验收的结果                |
|------------|------------------------------------------------------|-----------------------|
| 1. 控制台基础   | Spring Boot、Thymeleaf、PostgreSQL、MyBatis-Plus、Flyway | 启动服务，打开 Web 布局并读写项目配置 |
| 2. Git 浏览器 | 本地仓库接入、分支、提交历史                                       | 切换浏览分支，开发者工作区保持原分支    |
| 3. 代码对比    | 提交、版本区间、工作区、文件筛选                                     | 文件列表、增删行数与 Git 命令一致   |
| 4. AI 评审   | 模型配置、Prompt、结构化输出                                    | 选中文件后得到可解析、可定位的问题     |
| 5. 异步任务    | 虚拟线程、并发限制、SSE                                        | 可查看进度、取消、重试，刷新后恢复状态   |
| 6. 日常使用    | 行内定位、处理状态、历史报告、Markdown 导出                           | 可以从提交前自查一直操作到修复后复评    |
| 7. 质量增强    | 项目规则、上下文提取、分批与多模型适配                                  | 大型变更报告标注覆盖范围，可追溯模型和规则 |
| 8. 团队协作    | GitHub/GitLab Webhook、PR/MR、权限                       | 自动触发评审，按仓库权限查看结果      |

第一版以阶段 1～6 为目标。先以 PostgreSQL 和进程内任务执行器承载本机规模。微服务、消息队列、Redis、向量数据库、RAG、多 Agent、独立前端工程和完整多租户体系等到实际需求出现后再评估。

## 10. 第一版的日常使用流程

以提交订单取消功能为例，开发者完成代码后打开控制台。

1. 进入项目空间，选择 `order-server` 和当前工作区。
2. 检查暂存、未暂存和新建文件，核对差异与行数。
3. 勾选订单服务、Mapper 及关联文件，确认发送给模型的范围。
4. 选择模型和 Java 后端评审规则，重点检查并发与事务。
5. 点击开始评审，系统冻结本次差异并创建异步任务。
6. 任务完成后，点击高风险问题，查看行内评论和相关上下文。
7. 核实模型的判断，标记误报或确认问题，在开发工具中完成修改。
8. 重新读取当前工作区，以新快照发起复评，对照两份报告检查修复效果。
9. 核实评审覆盖范围和剩余问题后，由开发者决定何时提交 Git。

**首版验收标准**开发者能够回答三个问题。本次实际评审了哪些修改？每条建议对应哪段代码？修复后再次评审的结果如何？这三个问题分别对应差异可视化、模型上下文和问题定位能力。
