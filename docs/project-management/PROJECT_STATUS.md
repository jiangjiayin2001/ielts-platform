# PROJECT STATUS — 项目真实状态

> 状态：有效
> 依据：`git`、`services/java/pom.xml`、`apps/web/package.json`、`compose.yaml`、Flyway 迁移、实跑测试
> 最后核对：2026-12-28 · 维护人：项目维护 Agent（单 Agent 模式）

## 1. 一页事实

| 项 | 事实 | 怎么核的 |
|---|---|---|
| 仓库根 | `E:\桌面\雅思平台项目\ielts-platform` | `git rev-parse --show-toplevel` |
| 分支 | `develop`（默认集成分支；原 `feat/m1-2-practice-backend` 已于 2026-12-27 并入并删除）；`develop` 为默认集成分支；`main` 经 PR #40 对齐 `develop`，2026-12-28 由 `release/v0.2.0` 经 PR #42 发布 `v0.2.0`，再经 PR 把 `main` 合回 `develop`，两支内容一致 | `git branch --show-current` / `git diff origin/main origin/develop` |
| 仓库可见性与保护 | `public`；`develop`、`main` 均要求 PR（必需批准 **0**）+ 必需检查 `Web/Java/Python/OpenAPI` + 禁强推 + 禁删除，管理员同受约束 | `GET /repos/jiangjiayin2001/ielts-platform/branches/{develop,main}/protection` |
| 版本 | **`0.2.0`**（GitHub Release `v0.2.0`，2026-12-28；上一基线 `v0.1.0` 2026-12-24） | `pom.xml` / `pyproject.toml` / `package.json`×2 / `Chart.yaml` / `contracts/openapi/platform.yaml` 六处一致，另加两个 Dockerfile 的 jar 名与 `ai_service` 版本常量 |
| 里程碑 | M1 身份与管理员（完成）、M2 学习核心（词汇/练习/仪表盘基本完成）、M3 AI 批改（规则引擎 + ai-service 启发式端点，**T93 起默认走启发式**，AI 不可用自动降级规则引擎） | 见 `TASK_REGISTRY.md` |
| 数据库 | MySQL 8.4 容器 `ielts-platform-mysql-1`，库 `ielts_platform`，**V41**，**24 张表**（其中 vocab_* **10 张**） | `flyway_schema_history` / `information_schema` |
| 后端 | Spring Boot **4.2.1** / Java **21** / MyBatis 4.1.0，模块 `business-api`(8081) + `api-gateway`(8080) | `pom.xml` |
| 前端 | Vue **3.5.47** / Vite **8.4.1** / TypeScript **6.0.3** / Pinia 4 / vue-router 5，`apps/web` | `package.json` |
| AI 服务 | FastAPI **0.168.4** / uvicorn **0.58.0** / Python **3.12.16**，`src` 11 个 py；除健康检查/指标外新增 `POST /v1/writing/review`（确定性启发式打分，非模型调用） | `pyproject.toml` + `src` / `tests` |
| 工具链 | Node **24.19.0**、pnpm **11.25.0**、Maven **3.9.4** | `.tool-versions` |
| 运行镜像 | `ielts-web:m0-81`、`ielts-business-api:m0-61`、`ielts-api-gateway:m0-9`、`ielts-ai-service:m0-11`、`mysql:8.4@sha256:dda33…`、`redis:8.2.12@sha256:b5f8…` | `compose.yaml` |
| 端口 | gateway 8080、business-api 8081、ai-service 8000（均容器内）；宿主只发布 web `5173→8080` | `compose.yaml` |
| 契约 | `contracts/openapi/platform.yaml`，88 条路径 / 301 个 schema 组件 | 文件 |
| 词库数据 | 5057 词；`phonetic_uk` 5006、`phonetic_us` 5025、`audio_uk_url` 5054、`audio_us_url` 5054、`cefr` 5054、`illustration_url` **261**（T94 时 0，T95/T96 具体名词试点，Twemoji CC-BY 4.0） | `SELECT COUNT(*) … SUM(col IS NOT NULL)` |
## 2. 门禁真值（最近一次实跑，2026-12-28）

| 门禁 | 命令 | 结果 |
|---|---|---|
| 后端测试 | `services\java\mvnw.cmd -o -B test` | **546 例 / 0 失败 / 0 error**（business-api **527** + api-gateway 19），0 skipped（T98 新增 `OpsSystemServiceTest` 2 例 + `OpsAuditQueryServiceTest` 5 例） |
| 前端 | `corepack pnpm --filter @ielts/web check` | **48 文件 / 348 例通过** + `vue-tsc` + ESLint + Prettier + `vite build`，exit 0 |
| 契约 | `corepack pnpm -w run check:openapi` | **exit 0**（**88 条 path / 301 schema**，0 warning，2026-12-28 T98 复跑） |
| Python | `corepack pnpm check:python` | **exit 0**：ruff 通过 / 21 文件格式正确（含 tests） / mypy 11 文件无问题 / pytest **25 通过**（含写作 golden 回归 6 例 + 长度上限 2 例） |
| 生词本验收 | `scripts\e2e\vocabulary-notebook.ps1` | **9 项全 PASS**（匿名 401、9 个解析字段键齐全、`tags` 是数组、`topicLabel` 为中文、至少一条 `pos+CEFR+tags` 齐全、管理员 403） |
| 业务验收 | `scripts\e2e\vocabulary-books.ps1` | **70 项断言全 PASS**（A–H 边界、用户隔离、计划、筛选、删书、T71 自建词书 24 项、T72 软删除 3 项） |
| 冒烟验收 | `scripts\e2e\smoke.ps1` | **30 项全 PASS**（管理员链路、越权 403、导出、交卷、匿名 401） |
| 写作链路 | `scripts\e2e\writing-review.ps1` | **19 项全 PASS**（提交→轮询→报告 4 维度→同文幂等→改写 v2→两版对比 deltas→`model_id` 口径；默认 `ai-service-heuristic-v1`，`false` 时 `rule-based-v1`，AI 不可用时 `rule-based-v1-fallback`） |
| 写作指标 | 容器内带 token `GET /actuator/prometheus` | `writing_review_completed_total{engine="rule-based-v1"} 1.0`、`writing_review_processing_seconds_count{engine="rule-based-v1"} 1`（sum 0.04s）、`writing_review_failed_total 0.0`（镜像 `m0-51`，T89） |
| 仪表盘口径 | 学员账号实调 `GET /api/v1/dashboard` | `today.vocabReviewed = 12`（旧口径读 0 行表，恒为 0；SQL 已改 `vocab_reviews`，并有 `DashboardMapperVocabMetricTest` 守卫） |
| 远端 CI | GitHub Actions Release（复用 ci.yml） | **四作业全 success**：Web / Java / Python / OpenAPI（2026-12-28 0.2.0 tag 触发，run 已 completed） |
| 全量门禁 | 分段复跑（`ci:check` 串联组合本轮未重跑） | 四段全绿（2026-12-28 T98：web **48 文件 / 348 例** / Java **527+19** / Python 25 / OpenAPI **0 warning**）；上一次整体 `corepack pnpm ci:check` 为 2026-12-26 T89 后（197 秒 exit 0） |

`ci:check` 已能一次跑完并全绿（此前因 `check:openapi` 红灯、Python 脚本 trampoline 问题而必然失败）。Java 段用 `verify`（含打包），耗时最长，日常仍建议按改动范围分步跑，见 `docs/07`。

## 3. 能用的功能（已实现 + 已测试）

- 认证：注册/登录/刷新/登出/`/me`，JWT + refresh token 轮换，密码规则 8–20。
- 管理员：学员列表（脱敏、分页、导出限额）、详情、启停、审计；题库与试卷 CRUD、上下架；词书/标签/单词 CRUD；素材（AUDIO/IMAGE/PDF）上传、列表、删除与公开 `/media/**`；运营事件查询。
- 运维（OPS）：监控总览（`/ops`）、消息流（`/ops/events`）、系统健康（`/ops/health`）、系统与容量（`/ops/system`，T98：JVM/存储/DB+连接池/Redis/依赖探测/数据量）、审计日志（`/ops/audit`，T98：角色/动作前缀/结果/关键词/时间窗筛选 + 详情）、接口文档（`/ops/api-docs`）。
- 词汇：生词本展开行带完整解析（词性/双音标/分口音发音/CEFR/主题/标签/释义/搭配/例句，T92）；词书选择门禁（`/entry` 四态）、多选/取消、每书学习计划、学员自建词书（T71）、新词/复习/错词/已掌握四类任务、FSRS 复习调度、听音/拼写/语境填词/闪卡四种题型、生词本与收藏夹、词库检索（包含匹配，完全匹配/词首匹配优先，T97）、学习统计（按书隔离）、洞察报告。
- 练习：题库、开练、交卷、判分、历史、错题、机考外壳（计时、字号、帮助）。
- 写作：提交、ai-service 启发式打分（默认打开，`APP_WRITING_AI_ENABLED` 可关）、报告查看；AI 不可用时自动降级为规则引擎。
- 仪表盘：目标、今日任务、统计卡（今日词汇数与 word 流水一致，见 `TASK_REGISTRY.md` T80）。

## 4. 不真实/不可信的地方（现状，别当完成）

| 项 | 现状 |
|---|---|
| AI 写作批改 | 已有 ai-service `POST /v1/writing/review`（确定性启发式，**不是模型**）+ Java 降级链，容器内已联调通过；开关 `app.writing.ai.enabled` **默认打开（T93）**，学员看到的是启发式分值，AI 不可用时降级为规则引擎。`docs/03` 里的 Outbox→RocketMQ→Worker 链仍**不存在** |
| 消息队列 / 对象存储 / 可观测性 | 无 RocketMQ、无 OSS、无 OpenTelemetry 接入；文件存本地 `uploads` 卷 |
| 生产部署 | 只有 `compose` 与 kind + helm；`docs/08-ALIYUN-DEPLOYMENT.md` 是规划，未实施 |
| 学员自建词书 | T71 已上线：建/改名/删/加词/移词/词表，私有隔离，最多 20 本；暂不支持共享给他人（见 `docs/modules/vocabulary.md`） |
| 旧词汇 SRS | **已退役（T79 / ADR 0008，2026-12-27）**：三个旧端点（`/vocabulary/today`、`/{wordId}/review`、`/vocabulary/progress`）连同契约 schema 全部删除，实测均返回 404；`V38` 已 DROP 表 `vocab_progress`（执行前 0 行，全量备份 `_local/db-backups/ielts_platform_pre_v38_20261227.sql`）。生词本行上的「阶段 X/5」与阶段筛选一并删除 |
| Python 服务 | 除健康检查/指标外新增 `/v1/writing/review`；business-api 侧**默认调用（T93 起开关默认 true）**，`APP_WRITING_AI_ENABLED=false` 时退回规则引擎。`check:python` exit 0（pytest 25） |
| gateway 镜像 tag | `ielts-api-gateway:m0-9` 的编号与其他服务（web `m0-81` / business-api `m0-61` / ai-service `m0-11`）不在同一序列，但 api-gateway 源码最后改动 2026-12-24 = 镜像创建日，属命名不统一，不是内容落后（T83 已按此结论关闭） |

## 5. 环境与运行态（本机，2026-12-26）

- `docker compose` 起 7 个容器：web、api-gateway、business-api、mysql、redis、ai-service、m0-control-plane；business-api 与 web 均 healthy。
- 宿主可访问：`http://127.0.0.1:5173`（web，反代到 gateway）。gateway/business-api 端口**未发布**到宿主，只能经 5173 访问。
- 请勿用 `vite dev` 直连后端：Origin 不被允许，`/auth/refresh` 会 403。
- 数据库 root 密码在 `secrets/mysql_root_password`（不入库、不打印）。

## 6. 更新规则

- 本文件只在**里程碑推进或门禁数字变化**时改，日期与命令必须同步。
- 每次改动必须能追溯到 `TASK_REGISTRY.md` 的一行；写不出证据的状态不得进 §3。
- 历史数字（旧基线）不在此文件保留，查 `docs/archive/` 与 `docs/backlog/board.md`。