# T95 + T96 词库插图（试点 261 词）与配图接入学习链路

> 状态：已完成并部署（试点口径，未全量覆盖）
> 依据：`V40`/`V41` 迁移、`tools/vocab-illustrations/emoji_map.json`、`apps/web/public/illustrations/`、`VocabularyNotebookItemDto` / `VocabularyMistakeItemDto`、四个视图组件、容器内接口返回与实跑门禁

## 1. 问题

词库 5057 个词条只有文字：`/vocabulary/library` 每张卡片是首字母占位，背单词卡、生词本、错词本都没有视觉锚点。学员反馈「生词本里没有详细的解析」之后（T92 补了解析字段），配图成了下一个明显缺口。

难点在于**覆盖率**：雅思词库里大量是抽象词（`allocate`、`inevitable`、`subsidy`），给它们配图只能靠生成式模型硬编，十张里八张会误导。所以本次的取舍是**只覆盖含义单一的具体名词**，抽象词和多义词宁可空着——配错图比没图更糟。

## 2. 选型过程（为什么不是 AI 生成）

| 方案 | 覆盖率 | 质量风险 | 成本 | 结论 |
| --- | --- | --- | --- | --- |
| A. AI 逐词生成 | 接近 100% | 抽象词必错，风格难统一 | 5057 张 ≈ 20+ 小时 | 否 |
| B. 图标库按词映射（Twemoji） | 具体名词约 5–10% | 可人工复核，含义单一 | 分钟级 | **采用** |
| C. 抽象词按 topic 取话题图 | 100%（粗粒度） | 图与词不对应，等于装饰 | 低 | 否 |

图源：**Twemoji 15.1.0**（CC-BY 4.0），SVG 体积小（226 个文件共 375 KB），随 web 镜像发布。

## 3. 实现

### 3.1 文件命名：按图形码位，而不是按单词

首版按单词命名（225 个 SVG），治理自检立刻报 **22 条「内容完全相同的文件」**——`cafe`/`coffee`、`medicine`/`pharmacy`/`tablet` 这类同义词本来就该共用一张图。改为**按 emoji 码位命名**（`1f6eb.svg` = ✈️），词表只做映射，得到 **261 词 / 226 个文件**，磁盘上没有重复图。

### 3.2 两批词怎么来的

- **`V40`（225 词）**：人工挑选的高频具体名词，写在 `tools/vocab-illustrations/emoji_map.json`。
- **`V41`（+36 词）**：拉 Unicode 官方 `emoji-test.txt`（15.1），只收 `Objects` / `Animals & Nature` / `Food & Drink` / `Travel & Places` 四组、名字与词条**逐字相同**、且非 ZWJ 组合的图；再加一词多义黑名单（`link`、`pick`、`sake`、`nail`、`table`、`spring` 等）。规则从严，避免 `nail → nail polish` 这类偏差。

### 3.3 回填迁移

- `V40__vocab_illustrations_backfill.sql`（225 条）、`V41__vocab_illustrations_more_nouns.sql`（36 条）。
- 都写 `UPDATE vocab_words SET illustration_url = ... WHERE word = ... AND illustration_url IS NULL`：只填空值，将来人工替换过的图不会被迁移覆盖。
- 需要重放时（例如改了命名规则），`DELETE FROM flyway_schema_history WHERE version=...` + 清空 `illustration_url` 再重启 `db-migrate`。

### 3.4 配图出现的四个地方

| 位置 | 尺寸 | 组件 | 数据来源 |
| --- | --- | --- | --- |
| 词库卡片 | 40px | `VocabularyLibraryView.vue` | `VocabularyLibraryItem.illustrationUrl` |
| 单词详情抽屉 | 80px | `WordDetailDrawer.vue` | 同上 |
| 背单词卡（词形旁） | 38px | `VocabularyView.vue`（`study-illustration`） | `VocabularyStudyItemDto`（本来就有） |
| 生词本展开行 / 错词本行 | 22px / 30px | `VocabularyNotebookView.vue`、`VocabularyMistakesView.vue` | T96 新增 DTO 透传 |

无图的词**不渲染节点**，不塞占位图；卡片仍回退首字母。背单词卡的出现时机沿用 `word-face`（单词卡常驻、其他题型只在答对后出现），所以不会提前泄题。

## 4. 实测证据（2026-12-27）

- 数据库：`illustration_url` 非空 **261** / 不同 URL **226**（`SELECT COUNT(*), COUNT(DISTINCT illustration_url)`）。
- 迁移：Flyway `now at version v41`，`V40`/`V41` 均 `success=1`。
- 静态资源：`GET /illustrations/1f6eb.svg` → 200 `image/svg+xml`、`Cache-Control: public, max-age=604800`；旧按词命名的 `/illustrations/airport.svg` → 404（已删除，属预期）。
- 接口：临时收藏 `chair` 后 `GET /api/v1/vocabulary/notebook` 返回 `illustrationUrl=/illustrations/1fa91.svg`；`GET /notebook/mistakes` 的 item 含该字段（当前 7 条错词都是抽象词，值为空，符合预期）。
- UI：`_local/ui-verify/` 下截图 `t95-library-1440`、`t95-drawer-1440`、`t95-library-390`、`t95c-notebook-1440`、`t95c-notebook-390`，1440 与 390 布局均未破。
- 门禁：Java **519**、Web **46 文件 / 339 例**、pytest **25**、`redocly lint` exit 0、冒烟 30/30、`check-project.ps1` ERROR 0。

## 5. 已知限制

1. **覆盖率只有 5.2%**（261/5057）。emoji 库存到这就基本用尽：`propose.py` 用 760 个官方 emoji 名对 5057 词做严格筛选，扣掉已映射的 465 词后只剩 4 个候选（`link`/`pick`/`sake` 属多义陷阱，`x-ray` 可用）。再扩量只能人工映射到 400–600 词，或抽象词改用话题图（会牺牲「图与词对应」）。
2. `topic` 字段 5000 条为 `NULL`（只有 57 条有值），所以「按话题取图」这条路目前也没有可靠输入。
3. 词库搜索是 contains 而非前缀匹配，搜 `a` 时带图的词排在后面，看起来像「没有图」。**已由 T97 修好**（完全匹配 → 词首匹配 → 其余，见 `2026-12-27-t97-library-search-ranking.md`），但匹配范围仍是 contains。
4. 错词本接口在契约里是 `additionalProperties: true` 的松散对象，字段靠 DTO 保证，契约还没收紧。

## 6. 回滚

- 回填是纯数据更新：`UPDATE vocab_words SET illustration_url = NULL WHERE illustration_url LIKE '/illustrations/%'` 即可回到「无图」状态（前端会自动回退首字母）。
- 若要连迁移一起撤：先删两个迁移文件，再删 `flyway_schema_history` 里 `version in ('40','41')` 的行，重建 business-api 镜像。
