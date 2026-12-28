# 试卷包格式（formatVersion 1）

> 状态：有效（T58 实现）。对应接口：`POST /api/v1/admin/papers/import?dryRun=true|false` 与
> `GET /api/v1/admin/papers/{paperId}/export`。契约见
> `contracts/openapi/platform.yaml`（`AdminPaperImportRequest`、`AdminPaperImportResult`、
> `AdminPaperExportData`）。示例见 `samples/paper-package-sample.json`。

## 1. 顶层结构

```json
{
  "formatVersion": 1,
  "paper": {
    "title": "自编模拟卷 · Test 1",
    "module": "ACADEMIC",
    "source": "CUSTOM",
    "sourceRef": "SELF-2026-01",
    "difficulty": "MEDIUM",
    "description": "自编三部分小包"
  },
  "parts": [
    {
      "skill": "LISTENING",
      "partOrder": 1,
      "partLabel": "Part 1",
      "title": "Booking a course",
      "level": "B1",
      "instructions": "Questions 1–5. Complete the notes below.",
      "passageText": null,
      "audioUrl": "/media/self/listening-part1.mp3",
      "durationSeconds": 600,
      "questions": [ "<question 对象>" ]
    }
  ]
}
```

- `formatVersion` 固定为 `1`，其他值拒绝。
- `paper.module` 取值 `ACADEMIC` / `GENERAL_TRAINING`。
- `paper.source` 取值 `CAMBRIDGE` / `OFFICIAL` / `MOCK` / `CUSTOM`，缺省按 `CUSTOM` 处理。
- `parts` 至少 1 个；同一 `skill` 下 `partOrder` 不能重复；每个 part 至少 1 道题。
- `parts[].level` 为 A1–C2（现有 `question_sets.level` 列），缺省为 `B1`。
- 未知字段会被拒绝（400 `VALIDATION_ERROR`）。

## 2. question 对象

所有 T58 新增接口共用同一个 question 对象：

```json
{
  "number": 1,
  "type": "COMPLETION",
  "content": {
    "prompt": "Name of course: ____",
    "options": [],
    "blankCount": 1,
    "groupKey": "g1",
    "groupTitle": "Course details",
    "groupInstructions": null,
    "sharedText": null,
    "imageUrl": null,
    "pool": [],
    "minWords": null,
    "part": null,
    "bulletPoints": []
  },
  "answer": { "values": ["Hall"] },
  "explanation": { "text": "音频里说的是 Hall Building，注意拼写。" }
}
```

- `type` 取 `QuestionType` 全部 9 种：`SINGLE_CHOICE`、`MULTIPLE_ANSWER`、
  `TRUE_FALSE_NOT_GIVEN`、`YES_NO_NOT_GIVEN`、`MATCHING`、`COMPLETION`、`SHORT_ANSWER`、
  `ESSAY`、`SPEAKING_PROMPT`。
- `content` / `answer` / `explanation` 复用既有 `QuestionContent` / `QuestionAnswer` /
  `QuestionExplanation` 字段名，不得改名。
- 分类型校验由 `QuestionShapeValidator` 执行，错误统一 400 `VALIDATION_ERROR`，message 为中文：
  - `SINGLE_CHOICE`：`options` ≥ 2，`answer.value` 为合法选项键（A/B/C…）。
  - `MULTIPLE_ANSWER`：`options` ≥ 3，`answer.values` 至少 1 个合法键且不重复。
  - `TRUE_FALSE_NOT_GIVEN`：`answer.value` ∈ `TRUE` / `FALSE` / `NOT GIVEN`，接受 `T/F/NG` 简写并归一。
  - `YES_NO_NOT_GIVEN`：`answer.value` ∈ `YES` / `NO` / `NOT GIVEN`，接受 `Y/N/NG` 简写并归一。
  - `MATCHING`：`pool` ≥ 2，`answer.value` 在 `pool` 的键中。
  - `COMPLETION`：`blankCount` 1–10，`answer.values` 数量必须等于 `blankCount`。
  - `SHORT_ANSWER`：`answer.value` 非空且不超过 5 个词。
  - `ESSAY` / `SPEAKING_PROMPT`：允许 `answer` 为空（不自动判分），`content.prompt` 必填。

## 3. 导入

`POST /api/v1/admin/papers/import?dryRun=true|false`

- `dryRun=true`：不写库，返回 `{valid, errors, warnings, summary}`。`errors` 带路径，例如
  `parts[1].questions[3].answer: 填空题答案数量必须等于空格数`。有 error 时 `valid=false`。
  `summary` 为 `{parts, questions, bySkill, byType}`。
- `dryRun=false`：整包在**一个事务**里落库（试卷 → 各 part → 各题），任何一题失败整包回滚，
  返回 400 `PAPER_IMPORT_INVALID`。成功返回 `{paperId, parts, questions}`。
- 导入的试卷 `licenseStatus` 写为 `UNRATED`（现有枚举只有 `LICENSED/INTERNAL/UNRATED`，
  `UNRATED` 即未发布/未评级的草稿态，不直接发布）。
- 题目 `number` 留空时按该 part 内已有题号自动顺延；同一 part 内显式题号不能重复。

## 4. 导出

`GET /api/v1/admin/papers/{paperId}/export`

导出为与导入相同的格式（`formatVersion: 1`）：

- `paper` 只包含 `title`、`module`、`source`、`sourceRef`、`difficulty`、`description`；
  不导出 `licenseStatus`、`createdAt` 等内部字段。
- `parts` 与题目按原有顺序导出，`audioUrl` 原样带上。
- 导出的包可直接再交给 `import?dryRun=true` 校验（round-trip）。

## 5. 与数据库列的映射（T58 现状限制）

- `exam_papers` 没有 `source` / `source_ref` / `difficulty` 列：导入时把 `source` 与
  `sourceRef` 以 `"<source> · <sourceRef>"`（或单独的 `source`）写入 `source_label`，
  导出时再解析回 `source` / `sourceRef`；`difficulty` 只做枚举校验，不持久化，导出返回 `null`。
- `part` 的其余字段直接映射 `question_sets` 的既有列，题目映射 `questions` 的
  `number` / `seq` / `type` / `content_json` / `answer_json` / `explanation_json`。
