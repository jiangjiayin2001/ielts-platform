# MODULE MAP — 代码与模块的真实映射

> 状态：有效
> 依据：`services/java/business-api/src/main/java/com/ielts/platform/business/**`、`apps/web/src/**`、Flyway 迁移、`contracts/openapi/platform.yaml`
> 最后核对：2026-12-26（T84 之后重算）· 代码量按文件计数
> 重算命令：`Get-ChildItem <pkg> -Recurse -File -Filter *.java | Measure-Object`（前端同法按 `.vue` / `.ts` / `.spec.ts` 计）

## 1. 服务拓扑（实况）

| 服务 | 目录 | 端口（容器内） | 对外 | 说明 |
|---|---|---|---|---|
| web | `apps/web` | 8080（nginx） | 宿主 5173 | Vite 构建产物 + `/api` 反代到 gateway |
| api-gateway | `services/java/api-gateway` | 8080 | 未发布 | Spring Cloud Gateway，注入 traceId |
| business-api | `services/java/business-api` | 8081 | 未发布 | 唯一业务后端 + Flyway |
| ai-service | `services/ai-service` | 8000 | 未发布 | FastAPI 骨架 + 健康检查，无业务接口 |
| mysql | `mysql:8.4@sha256:dda33…` | 3306 | 未发布 | 库 `ielts_platform` |
| redis | `redis:8.2.12@sha256:b5f8…` | 6379 | 未发布 | 题库短缓存、限流 |

网络分段：`edge-network`（web↔gateway）、`backend-network`（gateway↔business）、`ai-network`（business↔ai）、`data-network`（business↔mysql）、`cache-network`（business↔redis）。

## 2. 后端模块（`business-api`，按包计文件数）

| 模块 | 包 | 文件数 | 主要职责 | 数据表 | 文档 |
|---|---|---|---|---|---|
| admin | `business.admin` | 112 | 学员管理、题库/试卷 CRUD、词书/标签/单词 CRUD、审计导出 | `users`、`user_profiles`、`audit_logs`、`question_sets`、`questions`、`exam_papers`、`vocab_*` | `05-API-CONTRACTS` |
| vocabulary | `business.vocabulary` | 104 | 词书选择、学习队列、FSRS 复习、收藏/生词本/文件夹、词库、统计与洞察 | `vocab_books`、`vocab_book_words`、`vocab_words`、`vocab_reviews`、`vocab_answer_logs`、`vocab_favorites`、`vocab_folders`、`vocab_settings`、`vocab_tags`、`vocab_word_tags`（10 张；V16 旧表 `vocab_progress` 已由 `V38` 删除） | `docs/modules/vocabulary.md` |
| practice | `business.practice` | 70 | 题库、开练、交卷、判分、历史、错题/强化、机考 | `question_sets`、`questions`、`practice_sessions`、`practice_answers` | `05-API-CONTRACTS` |
| identity | `business.identity` | 47 | 注册/登录/刷新/登出/`/me`、令牌轮换、限流 | `users`、`refresh_tokens`、`user_profiles` | `06-SECURITY` |
| ops | `business.ops` | 47 | 运营事件查询与导出 | `ops_events` | `05-API-CONTRACTS` |
| writing | `business.writing` | 34 | 作文提交、规则引擎评分、可选 AI 服务评分（默认开启，失败降级规则） | `writing_reviews` | `docs/modules/writing.md` + `09-ASYNC-AI-WORKFLOWS` §1.1 |
| asset | `business.asset` | 16 | 上传凭证与元数据（本地卷） | `assets` | `07-DEV-ENVIRONMENT` |
| dashboard | `business.dashboard` | 9 | 首页统计（今日词汇/题目、连续天数） | 多表只读 | `PROJECT_STATUS` §3 |
| goals | `business.goals` | 8 | 学习目标 | `learning_goals` | `05-API-CONTRACTS` |
| config | `business.config` | 9 | 安全、时区、Jackson、Spring 配置 | — | `07-DEV-ENVIRONMENT` |
| health | `business.health` | 4 | 健康检查（含依赖探测） | — | — |
| web | `business.web` | 6 | 通用 Web 配置（CORS、错误处理） | — | `06-SECURITY` |
| persistence | `business.persistence` | 2 | MyBatis/事务基础 | — | `adr/0006` |

模块内分层固定为：`api`（Controller）→ `service` → `repository`（接口）→ `repository/MyBatis*`（实现）→ `mapper` + `resources/mappers/**`（SQL）。Domain 行对象在 `domain/`，出入参在 `dto/`。

## 3. 前端结构（`apps/web/src`）

| 层 | 目录 | 规模 | 说明 |
|---|---|---|---|
| 视图 | `views/` | 38 个 `.vue`（含 `views/admin/`） | 学员端 + 管理端 |
| 组件 | `components/` | 33 个 `.vue` | 通用组件（AppButton、WordDetailDrawer 等） |
| 请求 | `api/` | 16 个 `.ts` | 与契约一一对应，路径常量集中 |
| 常量 | `constants/` | 路由、错误码、枚举、（历史）模块常量 | 路由唯一源 `constants/routes.ts` |
| 状态 | `stores/` | Pinia | `auth` 为主 |
| 测试 | `tests/` | 46 个 `.spec.ts` | Vitest + jsdom + Vue Test Utils |

## 4. 数据与迁移

- 迁移目录：`services/java/business-api/src/main/resources/db/migration`，当前最大 **V41**（`V18`/`V19` 历史空号，不得补；下一个可用号 V42）。
- 版本分段实况：V1–V9 骨架、V10–V11 身份、V12–V15 练习与试卷、V16–V41 词汇为主（`V38` 删旧表 `vocab_progress`、`V39` 词书选择软删除、`V40` 词库插图 URL 回填 225 词、`V41` 再补 36 词）（V20、V21、V23–V26 为题库/运营/账户/资产）。
- 表清单与访问边界：`docs/04-DATABASE-DESIGN.md`；`AGENTS.md` §5 的分段表已于 2026-12-26 按实际占用重写。

## 5. 部署与基础设施

| 位置 | 内容 | 状态 |
|---|---|---|
| `compose.yaml` | 7 服务 + 5 网络 + 3 卷 | 有效（本地唯一运行方式） |
| `infra/mysql/init` | 建库与账号脚本（与 helm `files/` 同名副本） | 有效 |
| `infra/redis` | 带密码启动脚本（helm 内有同名副本） | 有效 |
| `infra/helm/ielts-platform` | Chart：values + templates + files | 有效，未渲染验证（本机无 helm） |
| `infra/kind` + `scripts/kind` | kind 集群与镜像装载 | 有效 |
| `docs/08-ALIYUN-DEPLOYMENT.md` | 阿里云部署 | 规划 |

## 6. 已知的映射风险

1. `infra/helm/**/files/*.sh` 与 `infra/{mysql,redis}` 下脚本内容完全一致（哈希相同）：改动必须两边同步，由 `scripts/governance/check-project.ps1` 检测漂移。
2. `api-gateway` 与 `business-api` 各有一份 `ApplicationEnvironmentValidator`（内容不同，非重复）：改校验规则时容易只改一处。
3. 旧词汇端点与 `vocab_progress` 已按 `TASK_REGISTRY.md` T79 / ADR 0008 删除；仓库里只有迁移历史与 ADR 还会提到这张表，别再照着它写新代码。
