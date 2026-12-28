# AI IELTS Learning Platform

[![CI](https://github.com/jiangjiayin2001/ielts-platform/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/jiangjiayin2001/ielts-platform/actions/workflows/ci.yml)

面向个人雅思考生的备考平台：学员自助练习，管理员统一管学员账号，运维端看服务状态。

- **三种角色**：`STUDENT`（学员）、`ADMIN`（管理员）、`OPS`（运维，只看运维面板）。没有教师、机构、多租户，也不做班级与套餐额度（历史方案已废弃，见决策台账 D12–D14）。
- **一条主线**：注册登录 → 学员练习/背单词/写作 → 管理员看数据、管账号。
- **AI 现状**：写作批改已接 `ai-service`，但它是**确定性启发式**（词数/段落/衔接词/TTR/常见错误表），**不是大模型**，报告里自带「非官方分数」声明；ai-service 不可用会自动降级回 Java 规则引擎。真实模型调用尚未实现。

---

## 一、现在做到哪一步

| 里程碑 | 状态 | 说明 |
|---|---|---|
| M0 工程底座 | 完成 | Docker Compose 七服务（6 个常驻容器 + `db-migrate` 一次性 Job）、Flyway 到 **V41**（**24 张**业务表）、结构化日志与健康检查、Kind + Helm 部署链路验证 |
| M1-1 身份与管理员学员管理 | 完成 | 认证、令牌、限流、管理员学员管理 API + 后台页面、越权测试矩阵 |
| M1-2 学员练习（题库 + 作答 + 判分） | 可用 | 练习四表 + 四技能 + 试卷中心（`V15`）+ 题库（`V23`）、**9 种题型**（7 种自动判分 + 写作/口语待评分）、学员侧 7 个练习接口、接口文档页 `/docs`、冒烟脚本 |
| M1-3 词汇模块（背单词） | 可用 | 词库 **5057 词**、`vocab_*` **10 张表**（`V16`–`V41`）、五种学习模式、FSRS 复习、生词本/错词本/学习报告、**词书选择业务**（未选词书不能开始学）、**学员自建词书**（`V37`）、**英/美双音标 + 双口音音频**（T94）、**具体名词插图 261 词**（T95，`V40`+`V41`）、管理端词书与标签维护 |
| M1-4 写作批改与目标/运维 | 可用 | 写作提交与批改（`V21`：Java 规则引擎 + ai-service 启发式，**默认启发式**，失败自动降级）、学习目标（`V17`）、运维端总览/事件/健康（`V24`）、资产库（`V26`） |
| M1-5 起（真实模型评分、RocketMQ 异步、生产部署） | 未开始 | 见 `docs/11-ROADMAP.md`、`docs/08-ALIYUN-DEPLOYMENT.md`（均为规划稿） |

任务级状态**只看** [`docs/project-management/TASK_REGISTRY.md`](docs/project-management/TASK_REGISTRY.md)（`docs/backlog/board.md` 是早期台账，只到 T71，不要用它判断现状）。

## 二、已实现的能力

**认证与令牌**
- 注册（只会产出 `STUDENT`）、登录、刷新、登出、`/me`
- Access Token：JWT HS256，900 秒；Refresh Token：32 字节随机、库存 SHA-256、30 天、整族撤销、复用检测
- BCrypt cost 12；密码超过 72 字节直接拒绝；注册/登录/刷新按 IP + 邮箱双维度限流

**管理员后台与运维端**
- 学员列表：分页（默认 20 / 上限 100）、关键字搜索、白名单排序
- 学员详情、启用/停用（停用必须填原因，落 `audit_logs.note`，同事务撤销该学员全部 refresh 令牌）
- 状态变更并发安全：可选 `expectedStatus` 条件更新，冲突返回 `409 STUDENT_STATUS_CONFLICT`，重复提交幂等
- 账号管理、CSV 导出（带 BOM，行数上限 5000）、审计日志、仪表盘统计、资产库
- 运维端 `/ops`（仅 `OPS`）：总览指标、请求审计事件（`ops_events`）、健康检查、接口文档入口

**学员练习**
- 题库：`question_sets` + `questions`，**9 种题型**——单选、多选、判断（T/F/NG）、判断（Y/N/NG）、匹配、填空、简答（这 7 种自动判分）+ 写作题、口语题（不自动判分，交卷后标「待评分」）
- 接口：题库列表、筛选项、开练、看某次作答、交卷、看结果、练习历史，共 **7 个**，全部只走学员令牌
- 四技能：听力（音频播放器）、阅读（长文按 `pre-line` 保留换行）、写作（字数统计 + 最少词数提示）、口语（Part 1/2/3 + 纯前端计时）
- 判分口径：分母只用可判分题；一条可判分题都没有时 `scorePercent` 为 `null`，历史与结果页显示「待评分」而不是 0%
- 并发安全：交卷是 `IN_PROGRESS → SUBMITTED` 条件 UPDATE，重复交卷 `409 PRACTICE_SESSION_ALREADY_SUBMITTED`
- 越权：`user_id` 只来自 JWT，他人 session 一律 `404`；ADMIN 令牌访问练习接口 `403`

**词汇模块（背单词）**
- 词库：`vocab_words`（**5057 词**，含音标/CEFR/词性/例句/搭配/标签）+ `vocab_books` / `vocab_book_words`，一词可属多本书
- **入口门禁**：`GET /vocabulary/entry` 返回 `NO_BOOK` / `BOOK_EMPTY` / `READY` / `ALL_DONE`；未选书或选了空词书直接取任务队列一律 409，绝不出题
- 词书选择页：搜索、按适用考试筛选、多选/取消、每本独立学习计划（新词数、复习数、保留率、学习范围、听音/拼写开关）、详情抽屉；**取消选择是软删除**，重选复用原计划（`V39`）
- 学员自建词书：建/改名/删/加词/移词，私有（别人目录里不出现），上限 20 本（`V37`）
- 任务来源分层：新词 / 到期复习 / 错词强化 / 已掌握复习，新词与复习是**两道独立日配额**
- 学习模式 5 种：单词卡、看义选词、听音辨词、语境填词、拼写
- 复习调度：FSRS（`V27`），掌握口径唯一（`stability >= 21 天`）
- 发音：英音 5054 条、美音 5054 条本地 mp3（`/audio/uk|us/<word>.mp3`），英/美音标 5006 / 5025 条（T94）
- 词库检索：包含匹配（词形或中文释义），排序为**完全匹配 → 词首匹配 → 其余**（T97，搜 `port` 时 `port` 不再被 `airport` 挤到后面）
- 生词本、错词本、学习报告（周报/月报）、学习洞察（薄弱话题与最易错词）
- 管理端：单词增删改与批量导入、标签字典、词书维护（含适用考试）

**写作批改**
- 提交作文 → 状态机 `PENDING → COMPLETED/FAILED`，worker 抢占 + 最多 3 次重试；同文重复提交复用同一 `reviewId`，可改写生成 v2 并与上一版对比
- 评分引擎：ai-service `POST /v1/writing/review`（确定性启发式）优先，`model_id=ai-service-heuristic-v1`；AI 不可用时降级 Java 规则引擎 `rule-based-v1-fallback`；显式 `APP_WRITING_AI_ENABLED=false` 则只用规则引擎 `rule-based-v1`
- 报告固定 4 个维度 + 字数 + 置信度/局限声明，**不谎报来源**（`model_id` 由真正产出报告的引擎填写）

**平台底线**
- 统一响应信封 `{data, meta:{traceId}}` / `{error:{code,message,details,traceId}}`
- 错误码集中管理，不向前端泄漏堆栈；邮箱列表脱敏；密码、哈希、令牌永不返回
- `/api/v1/admin/**` 双闸：安全链 `hasRole('ADMIN')` + 服务层 `@PreAuthorize`；`/api/v1/ops/**` 只给 `OPS`
- Flyway 迁移只增不改，`V1`–`V41` 已应用（`V2`–`V9`、`V18`/`V19` 为历史空号，不要补占位文件）

## 三、尚未实现

- **真实模型评分**：现在只有启发式；prompt 版本、成本记账、模型路由都没有
- **异步化**：Outbox → RocketMQ → Worker 这条目标链路不存在，写作批改走的是同步 HTTP + 自带重试
- **对象存储**：上传目前落本地卷 `/media`，OSS/ACR 未接；生产 TLS、ACK 部署未做
- **插图只做了试点**：261 个含义单一的具体名词有配图（`V40` 225 + `V41` 36，Twemoji 图标，`/illustrations/<码位>.svg`），占 5057 词的 5.2%；图出现在词库卡片、单词详情、背单词卡、生词本展开行、错词本；抽象词与多义词故意留空，扩量方案见 `docs/modules/vocabulary.md` §7
- **听说训练**：语音转写与口语评分未做

## 四、技术栈

| 层 | 选型 | 版本 |
|---|---|---|
| Web | Vue 3 + TypeScript + Vite | 3.5.x / 6.0.x / 8.4.x |
| 业务后端 | Spring Boot（Servlet）+ Spring Security | 4.2.0 / 7.2.0 |
| 网关 | Spring Cloud Gateway（WebFlux） | 5.1.0 |
| AI 服务 | Python + FastAPI | 3.12.16 / 0.168.x |
| 数据库 | MySQL + Flyway | 8.4 |
| 缓存 | Redis | 8.2 |
| 持久层 | MyBatis 原生（3.5.x + mybatis-spring 4.1.x，见 `docs/adr/0006-*`；JdbcTemplate 只剩两处过渡期 + 健康探针，边界见 `docs/adr/0007-*` D7.3-b） | — |
| 构建 | pnpm Workspace + Maven Wrapper | 11.25.0 / 3.9.4 |
| 运行时 | Node.js / JDK | 24.19.0 / 21.0.4 |

版本以 `.tool-versions`、`package.json`、`services/java/pom.xml`、`services/ai-service/pyproject.toml` 及锁文件为准，**不要手动改版本绕过依赖问题**。

## 五、架构与端口

```text
Browser → Web :5173（Nginx，唯一对外端口）
        → API Gateway :8080（只转发 /api/**）
        → Business API :8081（唯一访问 MySQL 的业务入口）
        → MySQL :3306 / Redis :6379（仅容器网络）

db-migrate（一次性 Job）→ MySQL：Flyway 迁移
AI Service :8000（独立容器；只被 Business API 同步调用 POST /v1/writing/review，不接网关）
```

边界：Web、Gateway、AI Service 都不能直连 MySQL。AI Service **不对外暴露**，也不注册到网关。

## 六、目录结构

```text
ielts-platform/
├── apps/web/                        # Vue 3 前端
├── services/
│   ├── java/
│   │   ├── pom.xml                  # Maven 聚合
│   │   ├── api-gateway/             # 边缘路由
│   │   └── business-api/            # 业务单体（api / domain / service / repository 分层）
│   └── ai-service/                  # FastAPI
├── contracts/openapi/platform.yaml  # 接口契约唯一事实源（93 条 path）
├── infra/                           # mysql、redis、helm
├── tools/                           # 一次性数据工具（vocab-audio 抓发音/音标）
├── scripts/                         # ci-check、dev 脚本、kind 脚本、e2e、governance
├── data/                            # 运行时数据（不入库）：data/vocab-audio/{uk,us} 发音 mp3
├── _local/                          # 本机工作区（不入库）：db-backups、docker-ctx、ui-verify
├── docs/                            # 产品/架构/数据/接口/安全/环境/路线 + adr + backlog
├── collab/                          # 多 AI 协作：状态快照、决策台账、协作流程
├── AGENTS.md                        # 所有 AI agent 的协作与写权限规则
├── compose.yaml                     # 本地集成环境
└── .githooks/                       # pre-push 保护 main/develop
```

## 七、快速开始

前置：Node.js 24.19.0、JDK 21.0.4（`JAVA_HOME` 指向它）、Docker Desktop、`uv`。逐项安装与验证步骤见 [`docs/07-DEV-ENVIRONMENT.md`](docs/07-DEV-ENVIRONMENT.md)。

```powershell
# 1. 启用固定包管理器并安装依赖
corepack enable
corepack prepare pnpm@11.25.0 --activate
pnpm install --frozen-lockfile
Push-Location .\services\ai-service; uv sync --locked; Pop-Location

# 2. 启用 Git 钩子（阻止直接推送 main / develop）
.\scripts\dev\setup-git.ps1

# 3. 预检查（secrets/ 下四个密码文件必须存在）
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\check-mysql-secrets.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\check-runtime-secrets.ps1

# 4. 启动（顺序由 compose 依赖保证：mysql/redis healthy → db-migrate → business-api → gateway → web）
docker compose up -d --wait
docker compose ps

# 5. 访问
# http://localhost:5173                  Web（127.0.0.1:5173 也可，两端都已放行）
# http://localhost:5173/api/v1/health    链路连通性
# http://localhost:5173/docs             接口文档（Swagger UI，只读）
```

停止用 `docker compose stop`。**禁止 `docker compose down -v`**，它会删掉 MySQL 数据卷。

发音音频不在 Git 里（`data/vocab-audio`，约 442 MB），新克隆的仓库页面音频会 404，重建命令见 [`docs/07-DEV-ENVIRONMENT.md`](docs/07-DEV-ENVIRONMENT.md) §1.1。

## 八、质量门禁

```powershell
# 全量（合并前必跑）
corepack pnpm ci:check

# 按改动范围单独跑
corepack pnpm --filter @ielts/web check          # 类型检查 + ESLint + Prettier + Vitest + 生产构建
.\services\java\mvnw.cmd -B -f services\java\pom.xml verify
corepack pnpm check:openapi
corepack pnpm check:python
```

当前基线（2026-12-28 实测，T98 之后）：Java **546** 例通过（`business-api` 527 + `api-gateway` 19，0 失败）；Web **48 文件 / 348** 例通过，`vue-tsc` + ESLint + Prettier + vite build 全绿；契约 `redocly lint` exit 0（**93 条 path / 314 个 schema**，0 warning；T98 新增 `/api/v1/ops/system`、`/api/v1/ops/audit`、`/api/v1/ops/audit/{auditId}` 三条 path 与 17 个 schema 组件，T99 补学员端 5 条词汇 path 与 13 个 schema 组件）；`check:python` exit 0（pytest **25**）；数据库 **V41**、**24 张**业务表（`vocab_progress` 已删、`vocab_settings` 加 `deselected_at`、`vocab_words.illustration_url` 回填 261 条 / 226 个 SVG）；镜像 `ielts-web:m0-81`、`ielts-business-api:m0-61`。e2e：词书 `vocabulary-books.ps1` **70 项**、生词本 `vocabulary-notebook.ps1` **9 项**、写作 `writing-review.ps1` **19 项**、冒烟 `smoke.ps1` **30 项**，全 PASS（T95 部署后复跑 smoke 30/30、notebook 9/9、writing 19/19；词书 70 项为 T94 实跑，T95 未改动词汇接口）。

规则：**没实际运行的命令，不许写“通过”**。

## 九、分支与环境

| 分支 | 用途 |
|---|---|
| `main` | 生产，只接受 `release/*`、`hotfix/*`，打 `vX.Y.Z` 标签 |
| `develop` | 默认分支，所有 `feature/*` 合入这里 |
| `feature/<task-id>` / `fix/<task-id>` | 单个任务 / 单个缺陷，短生命周期，合入即删（2026-12-27 起不再有长期 `feat/*`：原 `feat/m1-2-practice-backend` 已并入 `develop`） |
| `release/vX.Y.Z` / `hotfix/<task-id>` | 发布验收 / 线上紧急修复 |

环境：本地开发 → `test` → `production`。细节见 [`docs/07-DEV-ENVIRONMENT.md`](docs/07-DEV-ENVIRONMENT.md)。

## 十、文档地图

入口：[`docs/README.md`](docs/README.md)（按“我想干什么”索引，并标注每篇状态）。

| 我要 | 去看 |
|---|---|
| 产品定位、角色、范围 | `docs/01-PROJECT-CHARTER.md` |
| 架构分层与服务边界 | `docs/03-ARCHITECTURE.md` |
| 表结构与数据访问边界 | `docs/04-DATABASE-DESIGN.md` |
| 接口与错误码（冻结） | `docs/05-API-CONTRACTS.md` + `contracts/openapi/platform.yaml` |
| 安全红线 | `docs/06-SECURITY.md` |
| 本地环境、分支、门禁 | `docs/07-DEV-ENVIRONMENT.md` |
| 为什么这么选 | `docs/adr/`（0001–0009） |
| 现在做到哪、谁在做 | `docs/project-management/TASK_REGISTRY.md` + `docs/project-management/PROJECT_STATUS.md` |
| 每个模块怎么用 | `docs/modules/`（词汇、写作、练习…） |

## 十一、协作规则

本仓库由多个 AI agent 协作开发，规则写在 [`AGENTS.md`](AGENTS.md)：角色与写权限、车道、共享文件锁、DoD 与必跑命令、交付报告格式。**只读任务卡就写代码 = 违规。**

## 十二、红线

- 不提交密钥、证书、真实用户数据或生产数据；`secrets/` 内容任何人不读不写不提交。
- 不执行 `docker compose down -v`，不删除未确认的本地文件或未提交改动。
- 不绕过登录、验证码或权限校验；管理员接口不新增 DELETE、不改角色能力（除非先改契约与 ADR）。
- 数据库迁移合并后只增不改；破坏性变更必须先有 ADR + 备份方案。
- 题目、音频、范文、阅读材料必须自制或已获授权。
