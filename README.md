<div align="center">
  <img src="src/main/resources/static/favicon.svg" width="80" height="80" alt="CodePrism 标志">
  <h1>CodePrism</h1>
  <p><strong>从一次 Git 变更出发，沿着代码追踪问题。</strong></p>
  <p>本地运行的 AI 代码评审工作台，支持差异浏览、跨文件评审、行内反馈与问题跟踪。</p>
  <p>
    <img src="https://img.shields.io/badge/Java-25-E76F00" alt="Java 25">
    <img src="https://img.shields.io/badge/Spring_Boot-4.1.1-6DB33F" alt="Spring Boot 4.1.1">
    <img src="https://img.shields.io/badge/Spring_AI-2.0.2-43853D" alt="Spring AI 2.0.2">
    <img src="https://img.shields.io/badge/MyBatis--Plus-3.5.18-3478C6" alt="MyBatis-Plus 3.5.18">
    <img src="https://img.shields.io/badge/PostgreSQL-17-4169E1" alt="PostgreSQL 17">
  </p>
  <p>
    <a href="#你可以用它做什么">功能</a> ·
    <a href="#运行截图">运行截图</a> ·
    <a href="#本地运行">本地运行</a> ·
    <a href="#第一次评审">第一次评审</a> ·
    <a href="#评审策略">评审策略</a> ·
    <a href="#部署与更新">部署与更新</a> ·
    <a href="#常见问题">常见问题</a>
  </p>
</div>

如果一次提交同时修改了接口、调用方和测试，CodePrism 会把选中的差异放在一起评审。你可以从报告里的问题直接跳到对应代码，核对修改前后的行为，再决定是否采纳建议。

> **代码会发送到哪里？** 工作台和数据库运行在本机。手动确认评审后，CodePrism 会把选中的差异及勾选的上下文发送给配置的模型服务。使用云端模型前，请检查仓库授权和敏感信息。需要让代码留在本机时，可配置本地 Ollama。

## 你可以用它做什么

| 功能 | 使用方式 |
| --- | --- |
| 工作台 | 按项目展开评审记录，独立搜索和翻页，从待处理问题跳到报告 |
| 仓库接入 | 导入本地 Git 目录或 HTTPS、SSH 远程仓库，同步远程分支 |
| 变更对比 | 查看单次提交、指定基准、两个分支或本地工作区的差异 |
| 代码浏览 | 搜索文件树，拖动分隔线，切换统一视图与左右分栏，预览 Markdown 变更片段 |
| AI 评审 | 选择文件，按需附带源码上下文和仓库规范，实时查看任务进度 |
| 问题跟踪 | 查看问题说明和修复建议，标记已确认、已修复、已忽略或误报 |
| 历史报告 | 对照两次评审，导出 Markdown，查看模型、覆盖范围与 Token 用量 |

## 运行截图

以下截图来自本地运行的 CodePrism。仓库、提交和评审结果均为演示数据。

### 工作台

展开项目查看最近的评审记录，或从待处理问题直接进入报告。

![工作台中的项目、评审记录和待处理问题](docs/dashboard.png)

### 代码变更

选择提交后，通过文件树定位变更。收起左侧菜单或拖动分隔线，可以为代码留出更多空间。

![批量查询订单的提交差异与文件树](docs/diff.png)

### 评审报告

先看整体结论，再点击风险条目跳到对应代码行。

![评审得分、整体结论与问题索引](docs/review.png)

### 行内反馈

对照修改前后的代码核实问题，查看修复建议并更新处理状态。

![订单查询代码下方的问题说明、修复建议和状态选择](docs/inline.png)

## 本地运行

准备 **JDK 25、Maven、Git 和 PostgreSQL 17**。页面由 Thymeleaf 和原生 JavaScript 提供，无需单独启动前端。以下命令在项目根目录执行。

### 1. 准备数据库

默认连接 `127.0.0.1:35432/codeprism`。已有可用的独立数据库和具有建表权限的账号时，可以直接进入下一步。

<details>
<summary>在已有 PostgreSQL 实例上创建账号和空库</summary>

使用数据库管理员账号连接实例，按实际环境调整端口和用户名。

```bash
psql -h 127.0.0.1 -p 35432 -U postgres -d postgres
```

在 psql 中执行以下命令，按提示设置密码。

```sql
CREATE ROLE codeprism LOGIN;
\password codeprism
CREATE DATABASE codeprism OWNER codeprism;
\q
```

</details>

首次启动时，Flyway 会自动执行[版本迁移](src/main/resources/db/migration)。正常启动无需手动执行 [schema.sql](src/main/resources/db/schema.sql)。

### 2. 配置数据库与模型

首次运行时复制[配置示例](src/main/resources/application.example.yml)。已有本地配置时请保留原文件。

```bash
cp -n src/main/resources/application.example.yml src/main/resources/application.yml
chmod 600 src/main/resources/application.yml
```

编辑 `src/main/resources/application.yml`。示例中的占位值需要替换，也可以通过下列环境变量提供实际值。

| 配置项 | 用途 |
| --- | --- |
| `spring.datasource.url` | PostgreSQL 地址、端口和库名 |
| `DATABASE_USERNAME` | 数据库账号，默认 `codeprism` |
| `DATABASE_PASSWORD` | 数据库密码 |
| `DEEPSEEK_APIKEY` | DeepSeek API 密钥 |

CodePrism 按 `prism.models` 的顺序选择**第一个密钥非空的模型**。示例默认优先使用 DeepSeek。使用 OpenAI 或 Ollama 时，将对应配置移到首位，或清空排在前面的密钥和占位值。使用 Ollama 前，确认本地服务已启动且模型名称与已安装的模型一致。

### 3. 构建并启动

```bash
mvn -version
mvn clean package
java -jar target/codeprism-0.1.0.jar
```

确认 Maven 输出的 Java 版本为 25。启动后打开 **[CodePrism 工作台](http://127.0.0.1:8097/)**，按 `Ctrl+C` 停止服务。依赖已缓存时，可用 `mvn -o clean package` 离线构建。

## 第一次评审

1. 在工作台点击 **导入项目**，输入已有提交的本地仓库根目录，或填写远程地址。远程访问使用本机 Git 凭据或 SSH 代理。
2. 在 **代码变更** 中选择提交。普通提交默认与第一父提交比较，分支比较以共同祖先为基准。想检查尚未提交的修改时，选择本地仓库的 **工作区变更**。
3. 从文件树定位改动，点击 **发起评审**。核对勾选范围，排除密钥、生产配置和无关文件，再点击 **确认评审**。
4. 在 **评审历史** 中查看结论。点击问题标题跳到代码行，核对证据和修复建议。修复后重新读取变更并发起新评审，即可对照两份报告。

**快捷键**　`J` / `K` 跳转文件，`N` / `P` 跳转问题。双击文件树右侧的分隔线可恢复默认宽度。

## 评审策略

默认将 96,000 字符以内的已选差异作为一次变更评审。模型结合删除行、新增行、调用关系和测试判断行为变化，并按根因合并问题。

超过 `prism.chunk` 时，系统分批提取证据，再结合候选问题与各文件的差异摘录统一复核。最终报告使用整体评分。覆盖不完整时会列出失败范围，并隐藏总分。

- **深度评审**会附带所选源码的上下文，累计最多 16,000 字符。
- **附带项目规范**会读取对应版本仓库根目录的 `AGENTS.md`。
- **重新评审**会再次发送原先选中的全部差异和上下文，可能产生新的模型费用。

系统提示词、评审规则和分批复核指令集中在 [prompts](src/main/resources/prompts)。修改模板后需要重新打包并启动。

## 部署与更新

本地配置不进入 Git 或 JAR。从项目根目录启动时，应用会读取 `src/main/resources/application.yml`。在其他目录部署时，显式指定配置文件。

```bash
java -jar codeprism-0.1.0.jar --spring.config.additional-location=file:/etc/codeprism/application.yml
```

按单实例运行。更新前等待评审完成或取消任务，备份数据库和配置，再停止旧进程、替换 JAR 并启动。默认只监听 `127.0.0.1:8097`。

<details>
<summary>通过 GitHub 或 GitLab 自动发起评审</summary>

设置 `prism.webhook-secret`，将 GitHub PR 或 GitLab MR 事件发送到 `POST /hooks/{项目ID}`。服务校验 GitHub SHA-256 签名或 GitLab Token，拉取 `origin`，按项目、合并基准和目标提交去重。

自动评审会直接向模型发送差异。启用前请确认仓库允许自动发送代码，且源提交能从该仓库获取。对外接入时仅代理 Webhook 路由，并保留应用要求的本机 Host。

</details>

<details>
<summary>启用只读报告分享</summary>

`access.admin-token` 留空时使用本机单用户模式。设置强随机令牌后启用 HTTP Basic，管理员使用账号 `admin`。在 `access.readers` 中将独立读者令牌映射到允许访问的项目 ID 列表。

读者使用账号 `reader` 和对应令牌访问 `GET /shared/{项目ID}` 或 `GET /shared/{项目ID}/{报告ID}`。仅在受信任的本机环境或 TLS 代理后使用。

</details>

## 常见问题

**删除项目会删除本地代码吗？**

不会。删除操作会在数据库中逻辑删除项目、评审和问题，磁盘上的仓库保留。重新导入同一路径会创建新项目。

**为什么工作区变更里没有远程仓库？**

远程仓库以未检出副本保存在 `.repositories/`，支持提交和分支评审。要检查未提交的代码，请导入本地工作目录。

**评审失败或只完成了一部分怎么办？**

先查看报告中的覆盖范围和错误提示，再检查模型密钥、余额、网络、超时及输出上限。单次 Git 命令输出限制为 512,000 字节。超出限制时，先缩小比较范围。

**已经手工执行了全量建表脚本怎么办？**

仅在确认现有业务表与 V5 全量结构一致、且没有 Flyway 历史表时，首次启动可追加 `--spring.flyway.baseline-on-migrate=true --spring.flyway.baseline-version=5`。后续启动移除这两个参数。
