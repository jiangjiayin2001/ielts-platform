# SOURCE OF TRUTH — 项目唯一事实来源

> 状态：生效中V治理基线，冲突时以本表为准）
> 本文件定义「哪类信息以什么为准」。任何与之冲突的文档、任务卡、聊天记录、AI 报告，一律以本表为准。
> 最后核对：2026-12-27（V41 / `ielts-business-api:m0-57` / `ielts-web:m0-77`）

## 1. 事实来源对照表

| 信息类别 | 权威依据 | 位置 | 校验方式 |
|---|---|---|---|
| 技术栈与版本 | 实际构建配置 | `services/java/pom.xml`、`apps/web/package.json`、`services/ai-service/pyproject.toml`、`.tool-versions`、`compose.yaml` 的 `image:` | 读文件；`governance/check-project.ps1` 比对文档中的版本串 |
| API 契约 | OpenAPI | `contracts/openapi/platform.yaml` | `corepack pnpm -w run check:openapi`V必须 exit 0） |
| 后端接口实现 | 源代码 | `services/java/business-api/src/main/**`VController + Mapper XML） | 契约与实现同 PR；新增路由必须出现在契约里 |
| 数据库结构 | Flyway 迁移 | `services/java/business-api/src/main/resources/db/migration/V*.sql` | `flyway_schema_history` 最新版本 = 文件名最大版本 |
| 线上库实际状态 | 在跑的 MySQL | 容器 `ielts-platform-mysql-1`，库 `ielts_platform` | `SHOW TABLES`（24 张）、`SELECT MAX(version)`（40） |
| 架构决策 | ADR | `docs/adr/NNNN-*.md`VAccepted 的正文不得改写） | 决策冲突先查 ADR |
| 业务规则 | 源代码 + 测试 | `service` 层 + `*Test.java` / `*.spec.ts` | 文档描述的规则必须能在代码里指到具体方法 |
| 功能状态 | 代码与测试证据 | `docs/project-management/TASK_REGISTRY.md` | 每行必须有「测试证据」列，写不出证据即不得标 DONE |
| 当前进度 | 任务登记表 | `docs/project-management/TASK_REGISTRY.md`V唯一状态源） | `docs/backlog/board.md` 是历史流水，冲突以登记表为准 |
| 项目路线 | 路线图 | `docs/project-management/ROADMAP.md` | 阶段目标，不代表已实现 |
| 目录与文件规范 | 规范文档 | `docs/standards/FILE_NAMING.md` | `check-project.ps1` 检查命名违规 |
| 文档写法 | 规范文档 | `docs/standards/DOCUMENTATION_STANDARDS.md` | 每份正式文档必须有状态头 |
| AI/开发作业规则 | AGENTS.md | `AGENTS.md` | 所有 agent 开工前必读 |
| 本地环境、镜像 tag、门禁数字 | 工程文档 + 实跑 | `docs/07-DEV-ENVIRONMENT.md` | 与 `compose.yaml` / helm values 一致 |
| 协作快照 | 快照文档 | `collab/00-状态快照.md` | 仅供人读，数字以 `PROJECT_STATUS.md` 为准 |

## 2. 冲突处理规则V必须按顺序走）

1. **先取证**：读源代码、迁移、OpenAPI、测试。任何一方都没有证据时，视为「未知」，不得写进正式文档。
2. **再判意图**：查 `docs/adr/` 与任务卡，确认当初为什么这么做。
3. **不迁就文档改代码**：文档写错了就改文档；文档表达的是被批准的设计而代码跑偏了，才改代码，并在交付里写明「实现漂移修正」。
4. **设计本身错**：提新 ADRV`Superseded` 旧决策），再改代码。
5. **记录冲突**：写入 `docs/project-governance/` 的审计报告，附两方证据与结论，不得静默删掉旧说法。

## 3. 状态词表V全项目统一，不得自造）

| 状态 | 含义 | 允许的证据 |
|---|---|---|
| 已设计 | 有文档/ADR，无代码 | 文档链接 |
| 已批准 | ADR Accepted 或用户明确同意 | ADR / 需求确认 |
| 已实现 | 代码存在，能跑通 | 代码路径 + 手工验证 |
| 已测试 | 有自动化测试且实际执行通过 | 测试类名 + 用例数 |
| 已验收 | 端到端在真实环境验证过 | 验收脚本输出 / 截图 |
| 已废弃 | 被取代，仅留档 | 取代它的文档/ADR |

写作纪律：**「已实现」不等于「已测试」**；**「已测试」不等于「已验收」**；只有前四步都过才能写「完成」。

## 4. 明确不是事实来源的东西

- `docs/milestones/**`、`docs/archive/**`：历史存档，只读，其中的「当前状态」一律过期。
- `collab/00-状态快照.md`、`docs/backlog/board.md` 的历史条目：叙述性记录，数字可能滞后一轮。
- 任何 AI 会话记录、交付说明、`.codebuddy/` 任务卡：过程稿，不是契约。
- 仓库内 `_local/`V`db-backups/`、`docker-ctx/`、`ui-verify/`、`vocab-ui-polish/`、`research/`、`archive-2026-12-26/`）：本机工作区产物，被 `.gitignore` 忽略、不入库、不作为依据；索引见 `_local/README.md`。V2026-12-27 由项目根目录外迁入，原名 `ielts-backup/`、`_tmp-docker/`、`_tmp-ui/`、`ielts-vocab-ui-polish/`、`_research/`、`_archive-2026-12-26/`。）

## 5. 目录一览V项目相关文件都在这一个仓库里）

| 路径 | 是否入库 | 用途 |
|---|---|---|
| `apps/`、`services/`、`infra/`、`contracts/`、`scripts/`、`db/` | 入库 | 代码、契约、脚本、迁移 |
| `docs/` | 入库 | 唯一文档体系V模块/ADR/治理/项目管理/标准） |
| `docs/project-management/progress/` | 入库 | 阶段性进展快照V人读，数字以 `PROJECT_STATUS.md` 为准） |
| `_local/` | **不入库** | 本机工作区：数据库快照V台账见 `docs/project-management/backups.md`）、镜像构建上下文、UI 截图、调研源码、历史过程稿 |

