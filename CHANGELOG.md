# 变更日志

> 口径：只记录对外可见的版本变更。版本号遵循 `vMAJOR.MINOR.PATCH`，且 `services/java/pom.xml`、`services/ai-service/pyproject.toml`、`apps/web/package.json`、根 `package.json`、`contracts/openapi/platform.yaml`、`infra/helm/ielts-platform/Chart.yaml` 六处必须一致；另需同步两个 Dockerfile 的 jar 文件名、`services/ai-service/src/ai_service/` 的 `__version__` 与 FastAPI `version`。
> 更细的任务级记录见 `docs/project-management/TASK_REGISTRY.md`；每轮交付的证据见 `docs/project-governance/deliveries/`。

## [未发布]

### 新增

- 运维端「系统与容量」（T98）：`GET /api/v1/ops/system` 一次返回运行时（版本/JVM/堆/线程/负载）、
  上传存储（根目录、文件数、占用、`truncated`、磁盘总量与剩余、按 `AssetKind` 聚合）、
  数据库（版本、Flyway 结构版本、总大小、Hikari 连接池、最大表）、Redis（状态/版本/内存/键数/命中率/客户端）、
  出站依赖探测（写作 AI `GET /health/readiness`，慢响应记 DEGRADED）与生产表行数；每段独立降级，单段失败不影响整体快照。前端新增 `/ops/system`。
- 运维端「审计日志」（T98）：`GET /api/v1/ops/audit`（角色/动作前缀/结果/关键词/时间窗 + 1 基分页 + 成功失败计数）
  与 `GET /api/v1/ops/audit/{auditId}`；非法参数统一 `OPS_INVALID_FILTER`，未知 id `OPS_AUDIT_NOT_FOUND`（新码）。前端新增 `/ops/audit`。
- 契约：补 `/api/v1/ops/system`、`/api/v1/ops/audit`、`/api/v1/ops/audit/{auditId}` 三条 path 与 17 个 schema 组件，
  `ErrorCode` 枚举新增 `OPS_AUDIT_NOT_FOUND`；计数由 **85 / 284** 更新为 **88 / 301**，Redocly 0 warning。
- 契约：补学员端 5 条已上线却无事实源的词汇接口（T99）：`GET /api/v1/vocabulary/study/review/queue`、
  `POST /api/v1/vocabulary/study/answer`、`GET /api/v1/vocabulary/stats`、`GET|PUT /api/v1/vocabulary/settings`、
  `GET /api/v1/vocabulary/tags`，共 5 条 path、6 个操作与 13 个 schema 组件（复习队列、答题请求/结果、统计三件套、
  标签字典）。计数 **88 / 301 → 93 / 314**。同时修正两处与实现不符的既有描述：`VocabularySettingsData.bookId`
  允许为 null（未选词书时 `GET /settings` 返回默认计划）、`/study/queue` 的 `limit` 上限由 500 更正为 100（超出静默夹取）。

### 修复

- 契约补全：学员端词库浏览 `GET /api/v1/vocabulary/library` 此前在 `contracts/openapi/platform.yaml`
  里完全缺失（前端 `apps/web/src/constants/routes.ts` 与词库页测试都在用），等于该接口没有事实源。
  现补齐 path、5 个查询参数（`tag`/`cefr`/`keyword`/`page`/`size`）与
  `VocabularyLibraryItem` / `VocabularyLibraryData` / `VocabularyLibraryEnvelope` 三个 schema，并写明：
  `page` 为 0 基、`size` 上限夹到 100、结果限定学员当前选中词书、检索排序为「完全匹配 → 词首匹配 → 其余」、
  仅 STUDENT 可调（匿名 401 / 管理员 403）、响应 `Cache-Control: no-store`。
- 文档口径：契约计数由 84 条路径 / 281 个 schema 更正为 **85 / 284**（T98 再增至 **88 / 301**），并把「3 条历史
  `no-ambiguous-paths` 警告」更正为实测 **0 warning**（`README.md`、`collab/00-状态快照.md`、
  `PROJECT_STATUS.md` 门禁表）。
## [0.2.0] - 2026-12-28

自 `v0.1.0`（2026-12-24）以来的第一个功能版本，区间 154 个提交。

### 新增

- 词汇：词库检索改为「完全匹配 → 词首匹配 → 其余」三级排序（T97）；词库卡片与详情抽屉接入 Twemoji 插图（261 词，CC-BY 4.0）；词库补全英/美双音标与音频。
- 生词本：每行可展开详细词条解析（音标、释义、例句、搭配、词性、CEFR、标签），1440 与 390 两种宽度均适配（T92）。
- 词书：学员自建词书（T71）；取消选择改为软删除（T72）。
- 写作：AI 批改链路（提交 → 轮询 → 四维报告 → 改写 v2 → 两版对比），默认启发式引擎，AI 不可用时自动降级规则引擎（T85 / T93）。
- 管理端：题库相关接口收敛（T84）。

### 变更

- 退役旧词汇 SRS 与 `vocab_progress`（T79）。
- 依赖升级：Spring Boot 4.2.1、FastAPI 0.168.4、uvicorn 0.58.0、mypy 2.5.0、ruff 0.17.8、TypeScript 锁 6.0.3。
- 分支体系收敛为 `main` / `develop` + `feature|fix|release|hotfix`（远端分支 31 → 2）；`main` 基线对齐 `develop`。

### 修复

- 词库检索排序（`port` / `form` / `man` 首屏命中）、生词本展开行缩略图布局。
- 文档与实现不一致 7 处（当前分支口径、FastAPI 版本、Python 门禁文件数等）。

### 安全与工程

- 新增密钥扫描脚本（`scripts/security/check-secret-leaks.ps1` 等）；仓库由 private 转 public 之前完成全历史 155 个提交的密钥审计。
- GitHub 分支保护：`develop` / `main` 要求 PR + 四检查（`Web` / `Java` / `Python` / `OpenAPI`）+ 禁强推 + 禁删除，管理员同受约束。
- 版本号跨语言统一（Java / Web / Python / Helm / OpenAPI 契约），两个 Dockerfile 里的 jar 文件名随版本同步。

## [0.1.0] - 2026-12-24

- 首个基线标签：M0 骨架、身份与管理员（M1-1）、OpenAPI 契约与四作业 CI、`main` / `develop` 分支模型与发布流水线。
