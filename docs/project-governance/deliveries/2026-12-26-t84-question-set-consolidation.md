# 交付说明：T84 管理端题库接口收敛

> 日期：2026-12-26
> 状态：已上线并验证（`ielts-business-api:m0-49` / `ielts-web:m0-72`，6 容器 healthy）
> 关联：`docs/project-management/TASK_REGISTRY.md`（T84）、`contracts/openapi/platform.yaml`

## 1. 问题

管理端题目集存在两套实现与两套 HTTP 契约：

- 新：`/api/v1/admin/question-sets`（`AdminQuestionSet*` 一套，内容库在用）。
- 旧：`/api/v1/admin/practice/question-sets`（`AdminPractice*` 一套，题库详情页在用），5 个 operation 长期标 `deprecated`。

两套 DTO 对题目的表示不同（旧 DTO 把 `content`/`answer` 当字符串，前端靠 `JSON.stringify`/`parseQuestionPrompt` 手动序列化），前端因此出现 `adminPractice.ts` + `adminQuestionSets.ts` 双入口。

## 2. 决策

统一到 `/api/v1/admin/question-sets`，旧路径整体下线，不做兼容层：

- 旧路径的 5 个 operation 已标记 `deprecated` 多轮，仓库内调用方只有本项目前端与 2 个脚本，可一次性迁移。
- 保留兼容层会让「两套 DTO」长期存在，正是本次要消除的重复实现。
- 旧契约中「题目集至少保留一道题」（409 `QUESTION_LAST_ONE`）属于产品语义，必须在新实现里等价保留。

## 3. 改动

### 3.1 后端

新增：

- `dto/AdminQuestionListDataDto.java`（`{ items: AdminQuestionCreatedDto[] }`）。
- `AdminQuestionSetController`：`GET /{id}/questions`（按 `seq` 升序）、`GET /{id}/questions/{questionId}`（不存在 404）。
- `AdminQuestionSetService.listQuestions / getQuestion`：先校验题目集存在，再按题组读题。
- `deleteQuestion` 补 `QUESTION_LAST_ONE` 冲突判断，保住旧「至少一道题」契约。

删除 17 个文件：

- `api/AdminPracticeController`、`service/AdminPracticeService`、`repository/AdminPracticeRepository`、`repository/MyBatisAdminPracticeRepository`、`mapper/AdminPracticeMapper`、`resources/mappers/admin/AdminPracticeMapper.xml`。
- 8 个旧 DTO：`AdminQuestionDto`、`AdminQuestionSetDataDto`、`AdminQuestionSetDetailDto`、`AdminQuestionSetSummaryDto`、`AdminQuestionSetListDataDto`、`CreateQuestionRequest`、`CreateQuestionSetRequest`、`PatchQuestionRequest`。
- 2 个测试：`AdminPracticeServiceTest`（14 例）、`AdminPracticeQuestionMutationTest`（8 例）。
- `domain/AdminQuestionSetRow`（删完引用后零引用）。

### 3.2 契约

- 新增 `GET /api/v1/admin/question-sets/{id}/questions`（`AdminQuestionListEnvelope`）与 `.../questions/{questionId}`（复用 `AdminQuestionCreatedEnvelope`）、`AdminQuestionListData` schema。
- 删除旧 5 个 path 与 8 个 schema，删除 3 个已无引用的请求体（`CreateAdminQuestionSetRequest`、`CreateAdminQuestionRequest`、`PatchAdminQuestionRequest`）。
- `redocly lint`：0 error，3 条既有 ambiguous/unused warning（与改动前同数）。

### 3.3 前端

- 删 `api/adminPractice.ts`；`api/adminQuestionSets.ts` 增 `listAdminQuestions(setId)`。
- `api/types.ts`：删旧 6 个 interface，`AdminPracticeQuestionType` 改为 `PaperQuestionType` 别名。
- `utils/practiceAdmin.ts`：改为结构化 —— `questionPromptOf` / `buildQuestionRequest`（直接产出结构化 `content`/`answer`/`explanation`）/ `contentOf`（补空数组）/ `questionToFormInput` / `optionLabelOf`；删除 `parseJsonObject`、`readString`、`readStringArray`。
- `utils/adminContentQuestion.ts`：新增 `questionExcerptOf`，`questionPromptExcerpt` 变薄封装（兼容试卷的字符串 content）。
- 视图/组件迁移：`AdminPracticeDetailView.vue`（首屏 `Promise.all` 拉元数据 + 题目列表，发布状态改「已发布/未发布」）、`AdminContentView.vue`、`ContentBankDetail.vue`、`ContentBankQuestionPickerDialog.vue`。

### 3.4 脚本

- `scripts/e2e/smoke.ps1` 第 9 段整体改新接口，并给 `Invoke-Json` 的 `ConvertTo-Json` 加 `-Depth 8`（否则嵌套 content 被压成 `System.Collections.Hashtable`）。
- `scripts/dev/seed-drills.mjs` 改结构化写入（不再 `wrap()`/`JSON.stringify`），并新增**标题幂等**：同名题目集已存在则跳过。此前重跑会产生重复题目集，本轮复现后已修复并清理重复行（`question_sets` 17 → 18 → 17）。

## 4. 验证（真实实跑）

| 项目 | 命令 | 结果 |
| --- | --- | --- |
| 后端测试 | `services\java\mvnw.cmd -o -B test`（clean 后） | **543 例 / 0 失败**（business-api 524 + api-gateway 19） |
| 前端门禁 | `pnpm --filter @ielts/web check` | **46 文件 / 333 例**，exit 0 |
| 契约 | `pnpm -w run check:openapi` | exit 0，3 warning |
| Python | `pnpm check:python` | exit 0（ruff / format / mypy 8 文件 / pytest 13） |
| 冒烟 | `scripts\e2e\smoke.ps1` | **30/30 PASS**（m0-49/m0-72） |
| 词书验收 | `scripts\e2e\vocabulary-books.ps1` | **67/67 PASS**（m0-49/m0-72） |
| 部署 | `docker compose up -d` + `docker compose ps` | **6 容器 healthy** |
| 治理自检 | `scripts/governance/check-project.ps1` | ERROR 0 |

用例数从 612（文档旧口径）变为 543 的差额可完整解释：删除 22 例（14 + 8）；其余为历史文档统计口径偏差，以本轮实测为准。

## 5. 踩坑与规范沉淀

1. **删除后端资源文件后必须 `mvnw clean package`**。`mvn package` 增量打包不会清理 `target/classes` 下已删的 `mapper/*.xml`，导致「源码与测试全绿、启动即 `ClassNotFoundException`」。本轮 `docker compose up -d` 失败即此原因。
2. **`docker compose up -d` 返回非 0 不一定是命令失败**：`db-migrate` 失败时 `web`/`business-api` 静默不启动，必须 `docker compose ps` 复核。
3. **脚本要幂等**：seed 类脚本必须按业务唯一键去重，否则重复执行污染数据。

## 6. 未完成 / 后续

- `docs/backlog/board.md` 历史行保持原样（历史记录不改写）。
- 前端未再补 `getAdminQuestion`（无调用方，治理自检会报零引用导出）。
- T85 写作 AI 批改链路仍 TODO；T72/T79 仍待用户确认（见 ADR 0008）。
