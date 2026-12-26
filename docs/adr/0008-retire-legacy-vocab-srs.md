# ADR 0008 — 旧词汇 SRS 接口与 `vocab_progress` 表的退役方案

> 状态：已批准（方案），**尚未执行删除**
> 依据：`contracts/openapi/platform.yaml`、`services/java/business-api/src/main/**`、Flyway `V1–V36`、2026-12-26 实测数据
> 最后核对：2026-12-26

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

### 步骤 2（下一个契约主版本，需用户确认后执行）

- 从 `contracts/openapi/platform.yaml` 删除三个 path（`getVocabularyToday`、`reviewVocabularyWord`、`getVocabularyProgress`）；
- 删除 `VocabularyController` 中对应 handler、`VocabularyService` 中对应方法、`VocabularyMapper.xml` 中对应语句；
- 删除 `vocab_progress` 相关的 domain/row 类；
- 跑 `check:openapi`、后端全量测试、`scripts/e2e/vocabulary-books.ps1`（43 项）确认无回归。

破坏性：老客户端调用会 404。因此必须先确认「无在用客户端」。

### 步骤 3（数据面，需单独确认）

- 新增 `V38__drop_legacy_vocab_progress.sql`：`DROP TABLE vocab_progress;`（**编号让位说明**：`V37` 已被 T71 自建词书唯一键占用，本任务从 `V38` 起）
- **执行前必须**：`mysqldump` 全库（现有 `ielts-backup` 目录的做法：`ielts_platform_pre_vNN_YYYYMMDD.sql`）；
- **不得**修改已有 V1–V36 迁移文件（Flyway checksum 会炸）；
- 回滚方式：从 dump 恢复该表（历史行本身是空表，风险极低）。

## 3. 为什么不能现在就删

| 理由 | 说明 |
|---|---|
| 破坏性契约 | 删 path 会让老版本 Web 客户端 404，属对外行为变更 |
| 破坏性迁移 | `DROP TABLE` 不可逆，必须先有 dump |
| 唯一事实源纪律 | `SOURCE_OF_TRUTH.md` 规定迁移只能新增，不得改写历史 |

## 4. 验收条件（执行步骤 2/3 时逐条勾）

- [ ] 全仓库 `grep -r "vocab_progress"` 只剩迁移历史与本 ADR
- [ ] `corepack pnpm -w run check:openapi` exit 0
- [ ] `services\java\mvnw.cmd -o -B test` 全绿（基线 ≥ 597 例）
- [ ] `scripts\e2e\vocabulary-books.ps1` 43 项全 PASS
- [ ] `SELECT COUNT(*) FROM vocab_progress` 在执行前留档（当前 0）
- [ ] 执行前 dump 文件落在 `ielts-backup\`，命名 `ielts_platform_pre_v38_<yyyymmdd>.sql`

## 5. 关联

- 任务：`TASK_REGISTRY.md` 的 T79
- 审计：`AUDIT-2026-12-26.md` §7 / §8
- 词汇模块设计：`docs/modules/vocabulary.md`
