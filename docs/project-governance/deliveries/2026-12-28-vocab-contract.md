# T99 交付说明：学员端 5 条词汇接口补契约

> 状态：已完成并合入 `develop`
> 依据：`VocabularyController` / `VocabularyStudyService` / `VocabularyPlanRules` / `VocabularyCatalogService`、
> 8 个词汇 DTO、`contracts/openapi/platform.yaml`、本轮真实容器实测与 jsonschema 回投校验

日期：2026-12-28
分支：`feature/t99-vocab-contract` → `develop`
范围：**只改契约**（`contracts/openapi/platform.yaml`），不动业务代码与前端。

## 1. 为什么补

这五条接口前端在调、后端在跑、测试在断言，但契约里一条都没有：

| 接口 | 前端调用点 | 契约现状（改前） |
| --- | --- | --- |
| `GET /api/v1/vocabulary/study/review/queue` | 复习任务页 | 缺失 |
| `POST /api/v1/vocabulary/study/answer` | 背单词提交答案 | 缺失 |
| `GET /api/v1/vocabulary/stats` | 学习统计 | 缺失 |
| `GET|PUT /api/v1/vocabulary/settings` | 学习设置 | 缺失（只有 `books/{bookId}/settings`） |
| `GET /api/v1/vocabulary/tags` | 词库标签筛选 | 缺失 |

后果不是「文档不好看」，而是没有事实源：客户端只能照着 `api/types.ts` 手写类型，后端 DTO 一改就静默漂移；新人接手只能读 Java 源码反推字段。

## 2. 做法（与 T98 同一套）

1. **先读源码**：`VocabularyController`（路由与响应包装）、`VocabularyStudyService`（队列/答题/统计/设置语义与边界）、`VocabularyPlanRules`（计划校验的唯一入口）、`VocabularyCatalogService.getTags`，以及 8 个 DTO：`VocabularyReviewQueueDataDto`、`VocabularyAnswerRequest`、`VocabularyAnswerDataDto`、`VocabularyStatsDataDto`、`VocabularyStateCountsDto`、`VocabularyTopicStatDto`、`VocabularyHeatmapDto`、`VocabularyTagDto`/`VocabularyTagListDataDto`。
2. **实机打一遍**：用学员账号 `ui.check.1225@example.com` 登录真实容器栈（`m0-61` / `m0-81`），逐个打成功分支与错误分支，记录**原始响应**，不靠猜。
3. **再写契约**：字段、可空、范围、枚举、错误码、缓存头全部按实测与源码填。
4. **回投校验**：把真实响应交给 jsonschema 按新 schema 校验，全过才算写完。

## 3. 契约新增内容

5 条 path、6 个操作、13 个 schema 组件；计数 **88 / 301 → 93 / 314**，`redocly lint` 0 warning。

| 操作 | operationId | 要点 |
| --- | --- | --- |
| `GET /study/review/queue` | `getVocabularyReviewQueue` | `limit` 1–100 默认 20（超出夹取）；`learnedCount`/`dueCount` + 与 `/study/queue` 同构的 `items`；无词书 409 `VOCABULARY_BOOK_REQUIRED` |
| `POST /study/answer` | `answerVocabularyStudyWord` | `rating` AGAIN/HARD/GOOD/EASY、`mode` MEANING_CHOICE/LISTEN_CHOICE/SPELLING/FLASHCARD/CLOZE；`elapsedMs` 可空、负值丢弃、超过一天夹到 86400000；未知字段拒收；返回 FSRS `state/stability/difficulty/intervalDays/dueAt` |
| `GET /stats` | `getVocabularyStudyStats` | 口径跟着「已选词书」走（没选书 totalWords=0）；`byState.NEW` 含未开始词；`byTopic` 按标签排序；`heatmap` 恒 30 条补零 |
| `GET /settings` | `getVocabularyStudySettings` | 未选书时 200 + `bookId: null` + 默认计划，不报错 |
| `PUT /settings` | `updateVocabularyStudySettings` | 部分合并，未传字段沿用原值；范围与枚举见 `VocabularyPlanRules`；无 active 书 409 |
| `GET /tags` | `listVocabularyTags` | 按管理员排序返回全量标签，未使用的标签 `wordCount: 0` |

## 4. 顺手修正的两处既有不实描述

1. **`VocabularySettingsData.bookId` 原本写死非空 UUID**。`VocabularyStudyService.settingsOf` 在学员没有任何 settings 行时返回 `bookId=null` 的默认计划（默认 20 新词 / 200 复习 / 0.9 / 听音+拼写开 / ALL），所以 `GET /settings` 真会返回 `null`。现改为 `oneOf [Uuid, null]` 并写明何时为 null。
2. **`/study/queue` 的 `limit` 上限写 500**。实现里 `MAX_QUEUE_LIMIT = 100`，超过 100 是**静默夹取**而不是报错。现改为 `maximum: 100` 并在描述里写明夹取行为，避免客户端以为能一次拉 500 张。

## 5. 实测证据（真实容器，2026-12-28）

成功分支（学员 token）：

- `GET /study/review/queue?limit=2` → 200，`learnedCount=31`、`dueCount=19`、`items` 2 条（`achievement`、`education`，含音标/例句/干扰项/标签）。
- `POST /study/answer {wordId, rating: GOOD, mode: FLASHCARD, elapsedMs: 1200}` → 200，`state=REVIEW`、`stability=0.8226516503826383`、`difficulty=10.0`、`intervalDays=1`、`dueAt=2026-12-29T08:04:12Z`。
- `GET /stats` → 200，`totalWords=5040`、`learned=28`、`mastered=0`、`dueToday=15`、`newToday=0`、`streakDays=1`、`targetRetention=0.9`、`newPerDay=20`、`byState={NEW:5012,LEARNING:19,REVIEW:9,RELEARNING:0}`、`byTopic` 8 条、`heatmap` 30 条。
- `GET /settings` → 200，`bookId=5cb3ff6b-…`、`20/200/0.9/true/true/ALL`；`PUT /settings {newPerDay:30}` → 200 回读 `newPerDay=30`（校验用 25）。
- `GET /tags` → 200，12 个标签（教育 11 / 环境 8 / 健康 10 / 科技 9 / 社会 8 / 工作 0 / 旅游 2 / 媒体 0 / 文化 2 / 政府 0 / 经济 7 / 生活 0）。

错误分支（契约里已写成 examples 的原文）：

| 请求 | 结果 |
| --- | --- |
| `rating: BAD` | 400 `VOCABULARY_RATING_INVALID`（The rating or study mode is invalid.） |
| `mode: NOPE` | 400 `VOCABULARY_STUDY_MODE_INVALID`（The study mode is invalid.） |
| `wordId: 00000000-…` | 404 `VOCABULARY_WORD_NOT_FOUND`（The word does not exist.） |
| body 带 `foo: 1` | 400 `VALIDATION_ERROR`（Request body is not valid JSON.） |
| `limit=0` | 400 `VALIDATION_ERROR`，details `field=limit / Must be at least 1.` |
| `limit=abc` | 400 `VALIDATION_ERROR`，details `field=limit / Must be an integer between 1 and 100.` |
| `newPerDay: 3` | 400 `VOCABULARY_PLAN_INVALID`，details `field=newPerDay / Must be between 5 and 200.` |
| `studyScope: FOO` | 400 `VOCABULARY_PLAN_INVALID`，details `field=studyScope / Must be one of ALL, UNLEARNED or FAVORITES.` |
| 匿名 `GET /tags` | 401 `UNAUTHORIZED` |

**Schema 回投**：临时 venv（`_local/.venv-contract`，jsonschema 4.26.0 + PyYAML）把契约内部 `$ref` 递归展开后校验真实响应，`review-queue / answer-request / answer-response / stats / settings-get / settings-request / settings-put / tags` **8 项全 PASS**（对应脚本 `_local/validate-vocab-contract.py`）。

## 6. 门禁

| 项 | 结果 |
| --- | --- |
| `pnpm -w run check:openapi` | exit 0，**93 path / 314 schema**，0 warning |
| `scripts/governance/check-project.ps1` | ERROR 0 |
| 业务代码 | 未改动（仅 YAML），Java/Web/Python 门禁由 CI 照常跑 |

## 7. 已知限制 / 没做

- **`bookId: null` 分支没有单独造新号实测**：该分支只在「学员一条 settings 都没有」时出现，为避免污染真实库，本轮以源码 `settingsOf` 的默认分支为准写进契约。后续可注册一个一次性学员验证一次。
- 契约仍只覆盖 HTTP 形状：FSRS 参数（初始 stability、desired retention 曲线）不在 OpenAPI 表达范围内，见 `docs/modules/vocabulary.md`。
- 管理端标签增删改（`/api/v1/admin/vocabulary/tags*`）此前已有契约，本轮未动。
