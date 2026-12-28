# ADR 0008 — 旧词汇 SRS 接口与 `vocab_progress` 表的退役方案

> 状态：**已执行**（步骤 1 于 2026-12-26、步骤 2+3 于 2026-12-27，用户确认「确定」后执行）
> 依据：`contracts/openapi/platform.yaml`、`services/java/business-api/src/main/**`、Flyway `V1–V38`、2026-12-27 实测数据
> 最后核对：2026-12-27

## 1. 背景

词汇模块在 V16 时期有一套 SRS 实现：`vocab_progress` 表 + 三个学员端接口

| 接口 | 现状（2026-12-26 实测） |
|---|---|
| `GET /api/v1/vocabulary/today` | 返回 200 但 `items` 恒空（读 `vocab_progress`，该表 0 行） |
| `POST /api/v1/vocabulary/{wordId}/review` | 能写，但写的行没有任何读取方（新链路读 `vocab_reviews`） |
| `GET /api/v1/vocabulary/progress` | 返回全 0 |

V27 起新链路改为 `vocab_reviews`（每 (user_id, word_id) 一行，FSRS 状态 + `last_review_at`），
词书门禁、计划、任务生成、统计全部围绕它实现。`vocab_progress` 从此只写不读、实际连写也没有，
线上表现为「学员首页今日背词数恒 0」——本轮已把仪表盘 SQL 改到 `vocab_reviews`（见
`DashboardMapperVocabMetricTest`），旧表与旧接口已无任何应用层引用。

前端侧：`apps/web/src/api/vocabulary.ts` 里对应的 7 个包装函数本轮已删除（全仓库 grep 无调用方）。

## 2. 决策

**分三步退役，不许跳步：**

### 步骤 1（已完成，2026-12-26）

- 契约中三个 operation 标 `deprecated: true` 并在 description 写明替代接口；
- 前端不再暴露任何调用入口；
- 仪表盘改读 `vocab_reviews`。

保留期：至少一个发布周期（让已有客户端不再依赖）。

### 步骤 2（已于 2026-12-27 执行）

- 从 `contracts/openapi/platform.yaml` 删除三个 path（`getVocabularyToday`、`reviewVocabularyWord`、`getVocabularyProgress`）及 8 个只被它们引用的 schema（`VocabularyItem`、`VocabularyTodayData`、`VocabularyTodayEnvelope`、`VocabularyReviewRequest`、`VocabularyReviewData`、`VocabularyReviewEnvelope`、`VocabularyReviewOutcome`、`VocabularyProgressData`、`VocabularyProgressEnvelope`），`VocabularyNotebookItem` 去掉 `stage`；文件 13535 → 13181 行；
- 删除 `VocabularyController` 三个 handler、`VocabularyService` 三个方法（含 `toItem`/`normalizeTodayLimit`/`requireResult`）、`VocabularyMapper.xml` 两个 resultMap + 五段语句（净删 188 行）、`VocabularyMapper`/`VocabularyRepository`/`MyBatisVocabularyRepository` 的 11 个方法；
- 删除 `vocab_progress` 相关类 7 个：`VocabularyProgressRow`、`VocabularyTodayRow`、`VocabularyItemDto`、`VocabularyTodayDataDto`、`VocabularyReviewDataDto`、`VocabularyProgressDataDto`、`VocabularyReviewRequest`；`VocabularyNotebookRow` / `VocabularyNotebookItemDto` 去 `stage`；
- 前端删 `types.ts` 四个旧接口与 `VocabularyNotebookItem.stage`，生词本页面去掉「阶段 X / 5」徽标、阶段筛选下拉与相关 CSS/用例（原本是永远显示 0 的假功能）；
- 跑 `check:openapi`（exit 0）、后端全量测试、`scripts/e2e/vocabulary-books.ps1`（**67 项**，见下）确认无回归。

破坏性：老客户端调用会 404。已确认无在用客户端（前端无任何调用点，实测三个路径均 404）。

### 步骤 3（已于 2026-12-27 执行）

- 新增 `V38__drop_legacy_vocab_progress.sql`：`DROP TABLE IF EXISTS vocab_progress;`（**编号让位说明**：`V37` 已被 T71 自建词书唯一键占用，本任务从 `V38` 起）
- **执行前已做**：`mysqldump` 全库落到 `_local\db-backups\ielts_platform_pre_v38_20261227.sql`（7,918,210 B，SHA-256 `FD1A4C70…A97968`，25 张 `CREATE TABLE`、末行 `Dump completed`）；
- **未**修改任何 V1–V37 迁移文件（Flyway `Successfully validated 28 migrations`）；
- 实测执行结果：`Migrating schema ielts_platform to version "38 - drop legacy vocab progress"` → `now at version v38`；库内业务表 25 → **24**，`vocab_progress` 存在性计数 0，`flyway_schema_history` 中 `version=38 AND success=1` 为 1 行；
- 回滚方式：从 dump 恢复该表（历史行本身是空表，风险极低）。

## 3. 为什么不能现在就删

| 理由 | 说明 |
|---|---|
| 破坏性契约 | 删 path 会让老版本 Web 客户端 404，属对外行为变更 |
| 破坏性迁移 | `DROP TABLE` 不可逆，必须先有 dump |
| 唯一事实源纪律 | `SOURCE_OF_TRUTH.md` 规定迁移只能新增，不得改写历史 |

## 4. 验收条件（2026-12-27 逐条核对结果）

- [x] 全仓库 `grep -r "vocab_progress"` 只剩迁移历史（`V16`、`V22`、`V38`）与本 ADR + 若干文档的历史叙述：代码侧 0 命中（`VocabularyMapper.xml` 只剩一句「已退役」注释，`DashboardMapperVocabMetricTest` 的断言是「SQL 不得再出现该词」）
- [x] `corepack pnpm -w run check:openapi` exit 0（`platform.yaml` validated）
- [x] `services\java\mvnw.cmd -o -B test` 全绿：**537 例**（business-api 518 + api-gateway 19），删测试后从 552 降到 537，不是回归（§4 旧稿写「≥597 例」是估算失真，以实测为准）
- [x] `scripts\e2e\vocabulary-books.ps1` **67 项**全 PASS（ADR 旧稿写 43 项，已过时）；另跑 `smoke.ps1` 30/30、`vocabulary-notebook.ps1` 9/9、`writing-review.ps1` 19/19
- [x] `SELECT COUNT(*) FROM vocab_progress` 执行前留档 = **0**；执行后表已不存在
- [x] 执行前 dump 落在 `_local\db-backups\`，命名 `ielts_platform_pre_v38_20261227.sql`（原计划的 `ielts-backup\` 已在 T88 整体迁入仓库内 `_local\`，见 `docs/project-management/backups.md`）

## 5. 关联

- 任务：`TASK_REGISTRY.md` 的 T79
- 审计：`AUDIT-2026-12-26.md` §7 / §8
- 词汇模块设计：`docs/modules/vocabulary.md`
