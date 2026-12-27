# T92 生词本每行可展开完整词条解析

> 状态：已完成并部署
> 依据：`VocabularyMapper.xml`、`VocabularyService`、`platform.yaml`、`VocabularyNotebookView.vue`、实跑测试与容器内接口返回

## 1. 问题

学员贴出生词本截图：列表每行只有「单词 + 音标 + 中文释义」，展开后也只有英文释义/搭配/例句，而 `abrasion` 这类词库没配例句的词展开几乎是空的。等于收藏完还得回词库页重新查一遍词性、发音、CEFR、主题。

根因不在前端样式，而在数据：`GET /api/v1/vocabulary/notebook` 的 item 只返回 `word/phonetic/meaningZh/meaningEn/collocation/exampleSentence/exampleTranslation`，词条上已有的 `part_of_speech`、`phonetic_uk/us`、`audio_uk/us_url`、`cefr`、`topic`、`tags` **根本没查出来**。

## 2. 后端改动

| 文件 | 改动 |
|---|---|
| `vocabulary/mapper/VocabularyMapper.xml` | `Notebook_Union` 的 `vocab_words` 分支补 `part_of_speech, phonetic_uk, phonetic_us, audio_uk_url, audio_us_url, cefr, topic, tags`；`selectNotebook` 由 `'FAVORITE' AS source` 改为聚合（`MAX(t.source)` + 8 个 `MAX(t.xxx)`），因为 union 后仍需按 `word_id` 归并；resultMap 构造函数补 8 个 `<arg>` |
| `vocabulary/domain/VocabularyNotebookRow.java` | 24 个组件，新增 8 个解析字段 |
| `vocabulary/dto/VocabularyNotebookItemDto.java` | 新增 `partOfSpeech/phoneticUk/phoneticUs/audioUkUrl/audioUsUrl/cefr/topic/topicLabel/tags` |
| `vocabulary/service/VocabularyService.java` | `toNotebookItemDto` 透出字段；`splitTags` 把逗号分隔字符串拆成去空白列表（空值返回 `List.of()`）；`topicLabel` 用 `VocabularyTopic.labelOf` 转中文，避免前端出现 `EDUCATION` 这种原始枚举 |

契约：`contracts/openapi/platform.yaml` 的 `VocabularyNotebookItem` 补上述字段（`tags` 为 `array<string>`，`topicLabel` 为必返字符串，未分类为「未分类」）。

## 3. 前端改动

- `apps/web/src/api/types.ts`：`VocabularyNotebookItem` 补 9 个可选字段。
- `apps/web/src/views/VocabularyNotebookView.vue`
  - 行摘要加词性小标签（`notebook-pos-*`），主音标改为「英音优先、旧单字段兜底」。
  - 展开区重做成解析卡：左「英 / 美」双音标 + 各自 🔊 按钮（`notebook-speak-uk-*` / `notebook-speak-us-*`，只把该口音音频交给播放器，没有再走有道兜底），右 CEFR / 主题 / `#标签` chips；下方英文释义、搭配、例句+翻译。
  - **缺什么就不显示什么**：没有美音音标也没有美音音频时不渲染美音块；英/美都没有时显示「暂无音标」（`notebook-ipa-none-*`）；没有例句时给一句「词库还没给这个词配例句，先按释义和搭配记住它」（`notebook-no-example-*`），不再留空白。
- `apps/web/src/tests/VocabularyNotebookView.spec.ts`：12 → 16 例，新增解析卡字段断言、分口音播放断言、无音标兜底断言。

## 4. 实测证据

```
# 后端全量
mvnw -o -B test   → Tests run: 533 (business) + 19 (gateway)，0 失败

# 前端全量
corepack pnpm -w run check:web → 46 文件 / 335 例通过；vue-tsc + eslint + prettier + vite build 全绿

# 契约
corepack pnpm -w run check:openapi → exit 0（3 条历史 no-ambiguous-paths warning）

# 容器内真实接口（学员 ui.check.1225，5 条收藏）
GET /api/v1/vocabulary/notebook →
{"word":"efficient","partOfSpeech":"adj.","phoneticUk":null,"phoneticUs":null,
 "audioUkUrl":"/audio/uk/efficient.mp3","audioUsUrl":null,"cefr":"B1",
 "topic":"TECHNOLOGY","topicLabel":"科技","tags":["technology","writing"], ...}

# 新增只读 e2e（可反复跑）
pwsh scripts/e2e/vocabulary-notebook.ps1 -AdminEmail admin@ielts.local -AdminPassword 'AdminDemo!2026'
→ 9/9 全部通过（匿名 401、9 个解析字段键齐全、tags 是数组、topicLabel 是中文、
   至少一条 pos+CEFR+tags 齐全、音标存在、管理员 403）

# 回归（部署后）
smoke.ps1 30/30、vocabulary-books.ps1 67/67、writing-review.ps1 19/19
```

真实页面截图（本机 Edge + playwright-core，`_local/ui-verify/`，不入库）：`_local\ui-verify\shots\t92-notebook-open-1440.png`（展开态）、`t92-notebook-all-open-1440.png`（全展开）、`t92-notebook-open-390.png`（手机 390×844）。

镜像：`ielts-business-api:m0-52`、`ielts-web:m0-74`，`docker compose ps` 6 容器 healthy；容器内 `assets/VocabularyNotebookView-*.js` 已含 `notebook-speak-uk` 等新 testid。

## 5. 已知限制（数据侧，不是代码问题）

- 词库全量 **5057** 个词实测填充率：`phonetic_uk`/`phonetic_us`/`audio_us_url`/`illustration_url` 均为 **0 条**，`audio_uk_url` 5054、`cefr` 5054、`example_sentence` 3638、`collocation` 3635、非空 `tags` 仅 60 条。
- 所以真实页面上多数词只会出现一个「英」音标块（音标取旧单字段 `phonetic`，音频取 `audio_uk_url`），不会有「美」块——这是数据现状如实呈现，不是渲染 bug。
- 要补齐双音标/美音音频/插图，需要走词库数据补全（外部词典导入 + 校验），属独立任务，不在本次范围。

