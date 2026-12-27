# 词汇模块（vocabulary）设计与业务规则

> 状态：有效（以代码与迁移为准）
> 依据：`services/java/business-api/src/main/java/com/ielts/platform/business/vocabulary/**`、`resources/mappers/vocabulary/VocabularyMapper.xml`、`db/migration/V16…V37`、`contracts/openapi/platform.yaml`
> 最后核对：2026-12-27（V41，T72 词书选择软删除、T95 具体名词插图试点 261 词；T79 旧 SRS 已退役）

## 1. 边界

- 入口：`/api/v1/vocabulary/**`（学员）；`/api/v1/admin/vocabulary/**`（管理员）。
- 依赖：MySQL（词库、复习状态、答案流水）、Redis（仅题库短缓存，词汇不用）。
- 不依赖：AI 服务、MQ。
- 出口给：`dashboard`（今日已背词数，读 `vocab_reviews`）。

## 2. 数据模型（10 张表）

| 表 | 关键列 | 唯一/约束 | 说明 |
|---|---|---|---|
| `vocab_words` | `id`、`word`、`phonetic`(旧单音标)、`phonetic_uk`、`phonetic_us`、`audio_uk_url`、`audio_us_url`、`illustration_url`、`part_of_speech`、`meaning_cn`、`meaning_en`、`example_sentence`、`example_translation`、`collocation`、`tags`、`topic`、`cefr`、`level` | `word` 唯一 | **5057 词**（T94 实测）。音标与音频覆盖率见 §7；`phonetic` 是导入期的单音标列，新数据只写 `phonetic_uk`/`phonetic_us` |
| `vocab_books` | `id`、`slug`、`name`、`level`、`exam_type`(V36)、`built_in`、`owner_user_id`(V36)、`sort_order`、`description` | `slug` 唯一；`(owner_user_id, name)` 唯一(V37) | 5 本预设书（`owner_user_id IS NULL`）＋学员自建书（`owner_user_id = me`）；MySQL 允许多行 NULL，预设书之间不受该唯一键约束 |
| `vocab_book_words` | `book_id`、`word_id`、`seq` | `(book_id, word_id)` 唯一 | 多对多：一词可属多书 |
| `vocab_settings` | `user_id`、`book_id`、`new_per_day`、`review_per_day`(V36)、`target_retention`、`study_scope`(V36)、`listen_enabled`、`spelling_enabled`、`selected_at`(V36)、`deselected_at`(V39) | `(user_id, book_id)` 主键 | **每书一份计划**；`deselected_at IS NULL` = 已选（V39 起取消选择是软删除，行与计划数字都保留） |
| `vocab_reviews` | `user_id`、`word_id`、`state`、`stability`、`difficulty`、`reps`、`lapses`、`wrong_count`、`correct_streak`、`last_wrong_at`、`last_review_at`、`due_at` | `(user_id, word_id)` 唯一 | FSRS 状态，**唯一学习进度源** |
| `vocab_answer_logs` | `user_id`、`word_id`、`mode`、`rating`、`correct`、`elapsed_ms`、`answered_at` | 追加写 | 周报/月报、正确率 |
| `vocab_favorites` | `user_id`、`word_id`、`folder_id` | `(user_id, word_id)` 唯一 | 收藏 |
| `vocab_folders` | `user_id`、`name`、`sort_order` | `(user_id, name)` 唯一 | 收藏夹 |
| `vocab_tags` / `vocab_word_tags` | 标签与关联 | 名称唯一 | 词库检索 |
| ~~`vocab_progress`~~ | ~~`stage`、`next_review_at`~~ | ~~`(user_id, word_id)` 唯一~~ | **已删除**：V16 旧 SRS 表 0 行，`V38`（T79 / ADR 0008）已 DROP，不要再引用 |

## 3. 业务规则（每条都能指到实现）

1. **未选书不得学习**：`GET /vocabulary/entry` 返回 `state` ∈ `NO_BOOK` / `BOOK_EMPTY` / `READY` / `ALL_DONE`；`NO_BOOK` 时 `GET /study/queue` 直接 409 `VOCABULARY_BOOK_REQUIRED`、空词书 409 `VOCABULARY_BOOK_EMPTY`。实现：`VocabularyStudyService.getEntry/getQueue`。
2. **选择是覆盖式且取消可逆**：`PUT /vocabulary/books {bookIds:[]}` = 全部取消 → 返回 `state=NO_BOOK`；非空则只保留提交的集合（`deselectBooksExcept` 软删除，写 `deselected_at`）。取消不删行、不动学习流水，也不会丢计划数字；重选时 `reactivateSettings` 先把 `deselected_at` 清回 NULL，`new_per_day` 等原样复用（T72）。空数组不得抛 500（已修 `NoSuchElementException`）。
3. **每书一份计划**：`PUT /vocabulary/books/{bookId}/settings`；新词 5–200、复习 20–1000、记忆率只收 0.8/0.85/0.9/0.95、范围 `ALL|UNLEARNED|FAVORITES`、听音/拼写开关；没传的字段沿用旧值。唯一实现：`VocabularyPlanRules.merge`（校验与合并集中在此，别处不得再写一套）。
4. **默认值**：新词 15、复习 200、记忆率 0.9、听音/拼写开、范围 `ALL`（`VocabularySettingsRow.DEFAULT_*`）。
5. **两道独立配额**：新词额度 = 今日已新建的复习行数；复习额度 = 今日到期数。`mode=MIXED|NEW|REVIEW`，响应带 `source`。实现：`getQueue`。
6. **任务来源分层**：新词（`selectNewStudyWords`，按 `study_scope` 过滤）、到期复习（`selectDueReviewWords`）、错词强化（`findMistakeWordsInBooks`）、已掌握复习（`countMasteredReviews` 口径）。不得把所有词混成一个随机队列。
7. **进度按书隔离**：`/vocabulary/stats` 的总量与分布、按状态、按话题统计，全部加词书过滤（`EXISTS/INNER JOIN vocab_book_words`）；取消一本后另一本的已学/已掌握不变。
8. **已掌握唯一口径**：`VocabularyMastery.STABILITY_DAYS = 21.0`（稳定度 ≥ 21 天）。SQL 里不得再写字面量。
9. **删书/取消选择不毁历史**：管理员删书、学员取消选择，都只删 `vocab_settings` 行，`vocab_reviews` / `vocab_answer_logs` 保留。
10. **数据归属**：所有查询以 JWT 的 `user_id` 为唯一过滤条件；管理端词书可见性 `owner_user_id IS NULL OR owner_user_id = me`。
11. **自建词书是私有资产**（T71）：`POST/PATCH/DELETE /vocabulary/custom-books*` 全部 `hasRole('STUDENT')`；`requireOwnedBook` 要求 `!built_in && owner_user_id = me`，否则 404 `VOCABULARY_CUSTOM_BOOK_NOT_FOUND`（不区分「不存在」与「不是你的」，避免探测他人书 id）。上限 20 本（409 `..._LIMIT`）、书名 ≤40 字符且同一 owner 下唯一（409 `..._NAME_TAKEN`，DB 唯一键兜底并发）、单次加词 ≤200（400 `..._INVALID`）。删书连带删 `vocab_settings` 行与 `vocab_book_words`（FK CASCADE），**不动** `vocab_reviews` / `vocab_answer_logs`。
12. **加词只取平台词库真实 wordId**：`insertBookWord` 用 `INSERT IGNORE` + `seq = MAX(seq)+1`，无效 id 静默剔除，全部无效才 400；移词幂等。

## 4. 边界条件 A–H ↔ 实现对照

| 场景 | 期望 | 实现/实测 |
|---|---|---|
| A 未选书 | 不能学，进选书页 | 学习页首步读 `entry` → `NO_BOOK` 即 `replace` 到 `/app/vocabulary/books?reason=no-book`；接口 409 |
| B 空词书 | 提示暂无单词 | 409 `BOOK_EMPTY` + 页面空态 |
| C 全学完 | 完成态 + 换书/复习入口 | `ALL_DONE` |
| D 只有到期复习 | 允许只复习 | `mode=REVIEW`，`items=0` 时不报错 |
| E 只有新词 | 允许只学新词 | `mode=NEW`，`source=NEW` |
| F 多本书 | 按范围并集出题 | 队列取所选书并集，配额按书累加 |
| G 切换词书 | 旧书进度不被污染 | 统计与队列都带 book 过滤 |
| H 退出再进 | 恢复进度、不重复建行 | `vocab_reviews` 按 `(user,word)` upsert；刷新后 `entry`/`queue` 一致 |

## 5. 接口清单（学员侧）

| 方法 | 路径 | 用途 |
|---|---|---|
| GET | `/vocabulary/entry` | 门禁四态 + 计划摘要 + 可用性 |
| GET | `/vocabulary/books` | 词书目录（`examType`、`keyword` 过滤，含每书统计） |
| PUT | `/vocabulary/books` | 覆盖式选择/取消 |
| POST | `/vocabulary/books/{bookId}` | 建书（管理端语义同源） |
| PUT | `/vocabulary/books/{bookId}` | 改书（名称/简介/难度/考试类型） |
| PUT | `/vocabulary/books/{bookId}/settings` | 每书计划 |
| GET | `/vocabulary/study/queue?mode=` | 学习队列（NEW/REVIEW/MIXED） |
| POST | `/vocabulary/study/answer` | 作答（写 `vocab_reviews` + `vocab_answer_logs`） |
| GET | `/vocabulary/stats` | 按书隔离的统计与分布 |
| GET | `/vocabulary/library` | 词库检索（标签/CEFR/关键词/分页） |
| GET | `/vocabulary/notebook` | 生词本/错词本；每行带 `partOfSpeech`/`phoneticUk`/`phoneticUs`/`audioUkUrl`/`audioUsUrl`/`cefr`/`topic`/`topicLabel`/`tags` 完整解析（T92） |
| GET/POST/DELETE | `/vocabulary/favorites`、`/folders` | 收藏与文件夹 |
| POST | `/vocabulary/custom-books` | 建自建词书（T71） |
| PATCH | `/vocabulary/custom-books/{bookId}` | 改自建书（书名/简介/难度/考试类型，未传字段不改） |
| DELETE | `/vocabulary/custom-books/{bookId}` | 删自建书（连带清计划行） |
| GET | `/vocabulary/custom-books/{bookId}/words?keyword=&limit=` | 书内词表（按 seq 升序，上限 200） |
| POST | `/vocabulary/custom-books/{bookId}/words` | 批量加词（≤200 个 wordId） |
| DELETE | `/vocabulary/custom-books/{bookId}/words/{wordId}` | 移出一个词（幂等） |

以上 6 个写/读操作统一返回**最新词书目录**（`editable` 标出「这本是我能改的」），前端直接替换整页数据，避免本地合并出偏差。`editable = !built_in && owner_user_id = me`（`VocabularyCatalogItemDto`）。

**已删除**（T79 / ADR 0008，2026-12-27）：`GET /vocabulary/today`、`POST /vocabulary/{wordId}/review`、`GET /vocabulary/progress`。三者只读写旧表 `vocab_progress`，契约、控制器、服务、mapper 语句与 domain/DTO 类已全部移除，实测返回 404；学习队列请用 `/vocabulary/study/*`，进度请用 `/vocabulary/entry` + `/vocabulary/stats`。

## 6. 测试证据

- 后端：`VocabularyStudyServiceTest`、`VocabularyCatalogServiceTest`、`VocabularyServiceTest`、`VocabularyAuthorizationTest`（20 例，含 T71 越权/重名）、`VocabularyCustomBookServiceTest`（11 例）、`VocabularyMapperXmlBindingTest`（3 例，钉住词表查询必须走 UuidTypeHandler，防 500 回归）、`AdminVocabularyBookServiceTest`（合计含在 609+ 例中）。
- 前端：`VocabularyBooksView.spec.ts`（19 例，含 T71 5 例）、`VocabularyView.spec.ts`、`VocabularyLibraryView.spec.ts`、`VocabularyNotebookView.spec.ts`（16 例，T92 加解析卡与分口音发音 2 例）、`AdminVocabularyBooks.spec.ts`（含在 46 文件 / 335 例中）。
- 端到端：`scripts/e2e/vocabulary-notebook.ps1`（**9 项**只读检查：401/生词本结构/9 个解析字段键齐全/tags 是数组/topicLabel 是中文/至少一条完整解析/音标存在/管理员 403）；`scripts/e2e/vocabulary-books.ps1`（**70 项断言**：A–H + 隔离 + 计划 + 筛选 + 删书清理 + T71 自建书 24 项 + T72 软删除 3 项）。

## 7. 已知限制

- **检索排序（T97）**：`/vocabulary/library` 仍是包含匹配（词形或中文释义），但排序改为「完全匹配 → 词首匹配 → 其余」，同级按字母序；无关键词时仍是纯字母序。没有相关性打分、没有命中高亮；`LIKE '%x%'` 不走索引，词库上万级要换全文索引或 ngram。

- **词条字段覆盖率（T94 实测，5057 词）**：`audio_uk_url` 5054、`audio_us_url` 5054、`phonetic_uk` 5006、`phonetic_us` 5025、`cefr` 5054、`example_sentence` 3638、`collocation` 3635、非空 `tags` 60、`illustration_url` 261（T95/T96）。缺的主要是复数/连字符/词组（`libraries`、`open-book`、`account for`）和 3 个 e2e 残留词（`e2etoken*`）；缺音标时前端显示「暂无音标」、缺美音时退回单音标，不编造。
- **插图只覆盖具体名词**（T95 起步）：`illustration_url` **261 条**（261/5057 ≈ 5.2%，`V40` 225 + `V41` 36），全部是词库里含义单一、画得出来的具体名词（`airport`、`ambulance`、`animal`、`zoo`…）。图源是 **Twemoji 15.1.0（CC-BY 4.0）**，SVG 随 web 镜像发布在 `/illustrations/<码位>.svg`；词库卡片、单词详情抽屉、背单词卡（词形旁 38px 缩略图）与生词本展开行（22px 缩略图）、错词本列表（词前 30px 缩略图）都会显示，映射表在 `tools/vocab-illustrations/emoji_map.json`，重跑 `fetch_illustrations.py` 可再生成、再由 `V40`/`V41` 那种 `UPDATE … WHERE illustration_url IS NULL` 回填（`V41` 的词用 emoji 官方名与词条逐字匹配筛出，避免 `nail → nail polish` 这类偏差）。
  - 为什么不全量：`allocate`、`inevitable`、`subsidy` 这类抽象词硬配图只会误导；多义词（`spring`、`paper`、`table`）一图一义也会错。**配错图比没图更糟**，所以宁缺勿滥。
  - 授权要求：CC-BY 4.0 必须署名，署名位置已固定三处——`apps/web/public/illustrations/ATTRIBUTION.md`、词库页页脚、本文档。换图源（AI 生成 / 商用图库）时必须先登记授权再入库。
  - **严格规则的候选池已经用尽（2026-12-27 实测）**：`_local/emoji/propose.py` 拿 Unicode 15.1 的 760 个 emoji 官方名对 5057 词做「逐字相同 + 限定四组 + 非 ZWJ」筛选，扣掉已映射的 465 词后只剩 **4 个**（`link` 🔗 / `pick` ⛏️ / `sake` 🍶 / `x-ray` 🩻），前三个都是一词多义陷阱，`x-ray` 是唯一可用的。也就是说 261 词基本就是这条自动路的尽头，再往上必须换成人工判断。
- 扩量路线（未定，需拍板）：① 人工映射到 400–600 个具体词（一次 30–50 词、每词人工确认「图形=词义」再入库）；② 抽象词改用「话题级插图」（technology / environment 每个话题一张，卡片按 `topic` 取图，不再一图一词）；③ AI 生成统一风格插图，成本高且需要逐张复核。
- 取消选择是软删除：`vocab_settings` 行留着（`deselected_at` 非空），重选复用原计划；真正删书（自建书/管理端删书）才硬删这些行（T72）。
- 旧 `vocab_progress` 表与三个旧端点已于 T79 删除（`V38` drop 表、端点 404）；老客户端若仍调用旧路径会拿 404，属预期。
- `vocab_books.is_active` 语义为「统计默认书」，**不参与学不学的判断**，容易误解，读代码时注意。
