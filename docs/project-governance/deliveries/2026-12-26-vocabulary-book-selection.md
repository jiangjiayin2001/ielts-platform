# 词书选择业务重做 + UI 精修 交付说明

日期：2026-12-26 · 仓库：`E:\桌面\雅思平台项目\ielts-platform` · 分支：`feat/m1-2-practice-backend`
状态：已交付（原文保留；后续变更见 `docs/project-management/TASK_REGISTRY.md`）
依据：当日实测（后端 595 例、前端 328 例、e2e 43 项断言、镜像 healthy）
镜像：`ielts-business-api:m0-45`（healthy）、`ielts-web:m0-69` · 数据库：V36

---

## 一、问题与根因（为什么之前「没选词书也能背单词」）

| 现象 | 真实根因（代码位置） |
|---|---|
| 未选词书也能进学习页并拿到词 | `VocabularyMapper.xml` 里 `selectDefaultBookId` / `findEffectiveBookId` 会回落到 `sort_order` 最小的词书，前端据此认为「有有效词书」 |
| 一个词书都没选时队列返回全部词库 | `selectNewStudyWords` 在 `bookId = null` 时不过滤，直接返回全库（5054 词） |
| 复习词不区分词书 | `selectDueReviewWords` / `countDueReviews` 只按 `user_id` 过滤 |
| 新词额度被复习挤占 | `getQueue` 把 `newPerDay` 当成队列总长，新词与复习共用一份配额 |
| 学习页进度恒 0% | `/vocabulary/progress`、`/today` 读旧表 `vocab_progress`（0 行），而学习流水写的是 `vocab_reviews` |
| 单词卡恒为「记住了」 | `VocabularyView.vue` 单词卡固定发 `GOOD`，正确率被污染 |
| 「已掌握」口径三处 | 21 天阈值同时写在 Java 常量与 SQL 字面量里 |

## 二、改造后的业务规则（已实现）

1. **入口必须过门禁**：`GET /api/v1/vocabulary/entry` 返回 `state` = `NO_BOOK` / `BOOK_EMPTY` / `READY` / `ALL_DONE`。`NO_BOOK` 时 `/study/queue` 返回 **409 `VOCABULARY_BOOK_REQUIRED`**，空词书返回 **409 `VOCABULARY_BOOK_EMPTY`**；前端首屏先读 `entry`，`NO_BOOK` 直接 `replace` 到 `/app/vocabulary/books?reason=no-book`（两层校验，前端拦不住时后端仍拒）。
2. **词书页支持完整选择语义**：`PUT /vocabulary/books {bookIds}` 是「提交即最终选择」的覆盖式写入；空集合 = 全部取消并回到 `NO_BOOK`；`GET /vocabulary/books?examType=&keyword=` 真筛考试类型与关键词。
3. **每本书一份学习计划**：`vocab_settings` 主键 `(user_id, book_id)`，新词 5–200、复习 20–1000、目标记忆率 4 档、学习范围 ALL/UNLEARNED/FAVORITES、听音/拼写开关；保存后下次进入不再重设。
4. **任务来源分层**：`/study/queue?mode=MIXED|NEW|REVIEW`，返回 `source`；新词额度 = 各书内今日新建复习行数，复习额度 = 今日到期数，**两道独立配额**。
5. **进度隔离**：`/vocabulary/stats` 的总量/已学/已掌握/今日到期、按状态分布、按话题分布，全部限定在已选词书内；「已掌握」唯一口径 `VocabularyMastery.STABILITY_DAYS = 21.0`，SQL 改为传参。
6. **取消/删书不毁历史**：取消选择只删计划行；管理端删书同样只删计划行，`vocab_reviews` / `vocab_answer_logs` 保留。

## 三、边界条件 A–H 实测对照

| 场景 | 期望 | 实测结果 |
|---|---|---|
| A 没有选词书 | 拦住，不能开始学 | 进 `/app/vocabulary` 被 `replace` 到 `/app/vocabulary/books?reason=no-book`；接口 409 `VOCABULARY_BOOK_REQUIRED` |
| B 选了空词书 | 提示该词书暂无单词 | 409 `VOCABULARY_BOOK_EMPTY`，页面显示空词书态 |
| C 词书全部学完 | 显示完成态 + 复习/换书入口 | `state=ALL_DONE`，学习页给完成卡片 |
| D 有到期复习、无新词 | 允许只复习 | `mode=REVIEW` 正常返回，`source=REVIEW` |
| E 有新词、无到期复习 | 允许只学新词 | `mode=NEW` 正常返回，`source=NEW` |
| F 多选词书 | 按范围生成任务 | 两本书并集内出词，配额按书累加 |
| G 切换词书 | 原书进度不被覆盖 | 取消另一本后 `learned` 保留；切回原书数字不变 |
| H 退出再进入 | 恢复进度、不重复建记录 | 重复 `entry` 状态一致，刷新页面不掉登录、不新建记录 |

## 四、实测证据（可复现）

| 门禁 | 结果 |
|---|---|
| 后端 `mvnw -o -B test` | **595 例 / 0 失败 / 0 error / 62 个测试类**（汇总 62 个 `surefire-reports/TEST-*.xml`） |
| 前端 `pnpm check` | **46 文件 / 328 例通过**，vue-tsc + ESLint + Prettier + vite build 全绿，exit 0 |
| 契约 `pnpm -w run check:openapi` | exit 0（3 条历史 `no-ambiguous-paths` 警告） |
| 业务验收 `scripts/e2e/vocabulary-books.ps1` | **43 项断言全部通过**（A–H + 用户隔离 + 计划保存 + 考试筛选 + 删书清理） |
| 真机截图 | `ielts-vocab-ui-polish/shots/books-2026-12-26/`，1440×900 / 1366×768 / 390×844 三档 + 守卫链路 |

## 五、UI 精修（本轮改的）

- 卡片信息分两层：考试/难度/总词量放进浅底 chip，已学/已掌握/待复习/进度独立一行，数字加粗；进度条 0.35rem→0.45rem 且底色加深（原来几乎看不见）。
- 操作区加上边框并 `margin-top: auto` 吸底，卡片等高；「选择这本 / 取消选择」从撑满整行改为内容宽，手机上再变全宽。
- 搜索按钮不再撑满半屏（AppButton 默认 `width:100%` 导致），考试筛选与「已选 N 本」右对齐；手机端筛选换行到第二行。
- 页面底部预留 sticky footer 高度，最后一行卡片不再被压住。
- 徽章收进 `.book-card__badges`，长标题两行截断时不再把「预设」挤到独立一行。

## 六、仍未做（明确列出，避免误以为已实现）

- **学员自建词书**：`vocab_books.owner_user_id` 已预留、前端有「自建」徽章，但没有创建/编辑接口。
- **取消后记住原计划**：取消选择会删计划行，重选回落默认 15/200；若要记住需加 `is_selected` 软删除列。
- **管理端题库两套前缀**：旧前缀 `/v1/admin/practice/question-sets` 仍在用（题目读写），已在契约标 `deprecated: true`，未合并 DAO。 **已于 2026-12-26 关闭（T84）**：旧前缀整体下线，统一到 `/api/v1/admin/question-sets`，见 `deliveries/2026-12-26-t84-question-set-consolidation.md`。
- `V34` 单文件约 1MB DML 未拆分；`V18`/`V19` 迁移号缺失是历史空号。

## 七、复现命令

```powershell
# 后端
$env:JAVA_HOME='D:\JAVAJDK21'; cd E:\桌面\雅思平台项目\ielts-platform\services\java; .\mvnw.cmd -o -B test
# 前端
$env:Path='D:\bysj\node\;'+$env:Path; $env:CI='true'
cd E:\桌面\雅思平台项目\ielts-platform\apps\web; corepack pnpm check
# 契约（必须在 workspace 根）
cd E:\桌面\雅思平台项目\ielts-platform; corepack pnpm -w run check:openapi
# 业务验收
cd E:\桌面\雅思平台项目\ielts-platform
pwsh -NoProfile -File scripts\e2e\vocabulary-books.ps1 -AdminEmail 'admin@ielts.local' -AdminPassword 'AdminDemo!2026'
# UI 截图（需要 playwright-core + 本机 Chrome）
node E:\桌面\雅思平台项目\ielts-vocab-ui-polish\scripts\books.mjs all
```
