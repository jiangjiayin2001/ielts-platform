# docs 导航（唯一入口）

> 状态：有效
> 依据：实际代码、Flyway 迁移、`contracts/openapi/platform.yaml`、自动化测试
> 最后核对：2026-12-26

> 先看这一页。每篇文档都标状态，状态决定你能不能信它。
>
> - **有效**：与当前代码一致，可作为实现依据
> - **冻结**：已评审通过，改动需走 ADR 或新 PR
> - **规划**：目标描述，尚未实现，不要当成现状
> - **历史**：M0 阶段存档，只读，可能包含与现状矛盾的内容

## 一、按你的目的找文档

| 我想…… | 看这篇 | 状态 |
|---|---|---|
| 知道产品做什么、给谁做、有哪些功能 | [01-PROJECT-CHARTER.md](01-PROJECT-CHARTER.md) | 规划（2026-12-24 已并入原 02-PRD） |
| 知道系统怎么分层、服务怎么切 | [03-ARCHITECTURE.md](03-ARCHITECTURE.md) | 有效 |
| 知道表怎么设计、数据谁能看 | [04-DATABASE-DESIGN.md](04-DATABASE-DESIGN.md) | 有效（以 V38 迁移为准） |
| 写接口、对齐字段与错误码 | [05-API-CONTRACTS.md](05-API-CONTRACTS.md) | **冻结**（事实源是 `contracts/openapi/platform.yaml`） |
| 知道试卷包导入导出格式（formatVersion 1） | [paper-package-format.md](paper-package-format.md) | 有效（T58） |
| 查安全红线（鉴权、管理员访问、密钥） | [06-SECURITY.md](06-SECURITY.md) | 有效 |
| 把本地环境跑起来、看分支与环境、跑测试门禁 | [07-DEV-ENVIRONMENT.md](07-DEV-ENVIRONMENT.md) | 有效（已并入原 10、13） |
| 部署到阿里云 | [08-ALIYUN-DEPLOYMENT.md](08-ALIYUN-DEPLOYMENT.md) | 规划 |
| 设计异步任务 / AI 工作流 | [09-ASYNC-AI-WORKFLOWS.md](09-ASYNC-AI-WORKFLOWS.md) | 现状+规划（§1.1 写作链路已实现，其余为规划） |
| 知道先做哪一步 | [project-management/ROADMAP.md](project-management/ROADMAP.md) | 规划 |
| 现在做到哪了 | [project-management/PROJECT_STATUS.md](project-management/PROJECT_STATUS.md) | **有效（状态唯一源）** |
| 有哪些任务、卡在哪 | [project-management/TASK_REGISTRY.md](project-management/TASK_REGISTRY.md) | **有效（任务唯一源）** |
| 数据库备份有哪几份、能不能互替 | [project-management/backups.md](project-management/backups.md) | 有效（文件在 `_local/db-backups/`，不入库） |
| 某一天做完了什么 | [project-management/progress/](project-management/progress/)（`进展-YYYY-MM-DD.md`） | 历史快照，数字以 `PROJECT_STATUS.md` 为准 |
| 判断"哪份文档能信" | [project-governance/SOURCE_OF_TRUTH.md](project-governance/SOURCE_OF_TRUTH.md) | 有效 |
| 命名与写作规范 | [standards/FILE_NAMING.md](standards/FILE_NAMING.md)、[standards/DOCUMENTATION_STANDARDS.md](standards/DOCUMENTATION_STANDARDS.md) | 有效 |
| 看模块与代码的对应关系 | [architecture/MODULE-MAP.md](architecture/MODULE-MAP.md)、[modules/vocabulary.md](modules/vocabulary.md)、[modules/writing.md](modules/writing.md) | 有效 |
| 看某次审计查出了什么 | [project-governance/](project-governance/)（`AUDIT-2026-12-26.md` 起） | 历史/留痕 |
| 查某个技术决策为什么这么定 | [adr/](adr/)（0001–0009：单仓与服务边界、服务通信与数据归属、认证令牌、并发与幂等、持久层选型、改用原生 MyBatis、分层与索引基线、旧词汇 SRS 退役方案、写作批改接 AI 的 HTTP+降级） | **冻结** |
| 多个 AI agent 怎么协作 | [../collab/README.md](../collab/README.md) + [../collab/05-协作流程手册.md](../collab/05-协作流程手册.md)（附录含派单模板与踩坑） | 有效 |
| 接一个具体开发任务 | [backlog/board.md](backlog/board.md) → 对应任务卡 | 有效 |

## 二、目录结构

```text
docs/
├── README.md                    # 本页：导航
├── 01-PROJECT-CHARTER.md        # 产品：定位、角色、功能、验收（原 02-PRD 已并入）
├── 03-ARCHITECTURE.md           # 架构：分层与服务边界（含「现状/目标」分层标注）
├── 04-DATABASE-DESIGN.md        # 数据：表、访问边界、索引、迁移纪律（V38）
├── 05-API-CONTRACTS.md          # 接口：响应信封、错误码（冻结）
├── 06-SECURITY.md               # 安全：认证、授权、管理员四道闸、密钥
├── 07-DEV-ENVIRONMENT.md        # 工程：本地环境 + 分支环境 + 测试门禁
├── 08-ALIYUN-DEPLOYMENT.md      # 工程：部署（规划）
├── 09-ASYNC-AI-WORKFLOWS.md     # 架构：异步与 AI 工作流（§1.1 现状 / 其余规划）
├── 11-ROADMAP.md                # 占位：已迁至 project-management/ROADMAP.md
├── paper-package-format.md      # 工程：试卷包导入导出格式（T58）
├── architecture/                # 模块与代码的真实映射（MODULE-MAP.md）
├── standards/                   # 命名与文档规范（FILE_NAMING / DOCUMENTATION_STANDARDS）
├── modules/                     # 业务模块设计（vocabulary.md / writing.md）
├── project-management/          # PROJECT_STATUS / ROADMAP / TASK_REGISTRY / backups / progress/
├── project-governance/          # SOURCE_OF_TRUTH、审计报告、交付说明
├── adr/                         # 决策记录（0000 模板 + 0001–0009）
├── backlog/                     # 任务看板与任务卡（历史流水，状态以 TASK_REGISTRY 为准）
├── milestones/                  # M0 历史：验收报告存档（合并件），只读
└── archive/                     # 已废弃但需留痕的文档
```

编号跳过 02、10、12、13 是刻意的：它们已被合并或迁移，编号不复用，避免旧链接和旧记忆指错地方。

## 三、谁可以改哪篇

| 文档 | 写权限 |
|---|---|
| `01`、`11` | 主控（L1），改前需用户确认范围 |
| `03`、`04`、`05`、`09` | 架构车道（A1）；`05` 已冻结，改动等同改契约 |
| `adr/**` | 架构车道（A1），新增编号递增，已 Accepted 的正文不得改（只能追加 Superseded 说明） |
| `06`、`07`、`08` | 工程 / DevOps 车道（D1） |
| `backlog/board.md` | **只有 L1** |
| `backlog/*.md` 任务卡 | L1 起草，执行 agent 只读 |
| `milestones/**` | 只读归档，不再更新 |

## 四、约定

1. **不加新编号文档**：需要新主题时先在本页登记；决策进 `adr/`，模块进 `modules/`，规范进 `standards/`，状态与任务进 `project-management/`，审计与交付进 `project-governance/`。
2. **单事实源**：接口以 `contracts/openapi/platform.yaml` 为准，项目状态以 `project-management/PROJECT_STATUS.md` 为准，任务以 `TASK_REGISTRY.md` 为准，技术选型以 `adr/` 为准，判断"信谁"看 `project-governance/SOURCE_OF_TRUTH.md`。
3. **文档与代码同 PR**：改行为必须同步改文档，否则 PR 不通过评审。
4. **历史不动**：`milestones/`、`archive/` 保持原样，作为审计留痕；其中"当前状态"一律不代表现状。

## 五、整理记录

| 日期 | 动作 |
|---|---|
| 2026-12-24 | `02-PRD.md` 并入 `01`；`10-TESTING-QUALITY.md`、`13-BRANCHING-AND-ENVIRONMENTS.md` 并入 `07`；`12-MULTI-AGENT-WORKFLOW.md` 迁至 `collab/05-协作流程手册.md`；9 份 M0 报告合并为 `milestones/M0-历史存档.md` |
| 2026-12-24 | 产品范围删除教师/机构/多租户，角色收敛为 STUDENT + ADMIN，`04`、`06` 按新模型重写 |
| 2026-12-24 | 根目录 `README.md` 重写（状态、能力、门禁、文档地图按现状重排）；删除过期的 `CODEX.md`（有效约束并入 `AGENTS.md`）与 `prompts/` 早期派单提示词；清理 `tmp/` 构建垃圾与 `milestones` 下的执行日志 |
| 2026-12-25 | 删除 `milestones/README.md`（2026-12-23 的计划快照，其中的"当前架构/当前状态"与代码矛盾，现状以本页与 `backlog/board.md` 为准）；`collab/02-派单模板.md`、`collab/04-踩坑与命令.md` 并入 `collab/05-协作流程手册.md` 附录 A/B |
| 2026-12-26 | 治理收尾：重建 `m0-46`/`m0-70` 并同步四处 tag；删死组件 `AdminPaperFormDialog.vue`；新增 `DashboardMapperVocabMetricTest`；新增 `adr/0008-retire-legacy-vocab-srs.md`（T79 退役方案，待确认） |
| 2026-12-26 | T71 学员自建词书上线：`V37` 唯一键 + 6 个 `/vocabulary/custom-books*` 端点 + 契约 5 path/5 schema + 前端新建/改名/删除/加词/词表；e2e 扩到 67 项；镜像 `m0-48`/`m0-71`；详见 `project-governance/deliveries/2026-12-26-t71-custom-books.md` |
| 2026-12-26 | T84 题库接口收敛：管理端题目集统一到 `/api/v1/admin/question-sets`（新增 2 个只读端点、删 17 个旧文件、契约删 5 path/8 schema、前端与 3 个脚本迁移）；镜像 `m0-49`/`m0-72`；Java 543 例、Web 333 例、冒烟 30/30、词书 67/67；详见 `project-governance/deliveries/2026-12-26-t84-question-set-consolidation.md` |
| 2026-12-26 | 治理自检增强（T87）：`check-project.ps1` 增第 13 项（`target/classes` 陈旧资源判 ERROR）与第 14 项（现状文档引用路径是否存在）；据此修正 `MODULE-MAP` 代码量、`04`/`README` 的 V36 说法、`07` 指向已删文档的引用 |
| 2026-12-26 | T85 写作批改接 AI 服务（Step 1）：ai-service 新增 `POST /v1/writing/review`（确定性启发式）+ 4 例 pytest；Java 增 `WritingReviewOutcome` / `AiServiceWritingReviewer` / `DegradingWritingReviewer` / `WritingProviderConfiguration`，worker 改用 `runReview` 并把真实 `model_id` 落库；新增 `adr/0009-writing-review-ai-http-degrade.md`；`09` 拆「现状/目标」；默认关闭、镜像未重建（T88）；详见 `project-governance/deliveries/2026-12-26-t85-writing-ai-review.md` |
| 2026-12-26 | 治理轮：新增 `architecture/`、`standards/`、`modules/`、`project-management/`、`project-governance/`、`archive/`；`11-ROADMAP.md` 迁至 `project-management/ROADMAP.md`（原路径留占位）；建立 `SOURCE_OF_TRUTH.md`、`FILE_NAMING.md`、`DOCUMENTATION_STANDARDS.md`、`PROJECT_STATUS.md`、`TASK_REGISTRY.md`；审计报告见 `project-governance/AUDIT-2026-12-26.md` |
