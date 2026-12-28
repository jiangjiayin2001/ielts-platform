# 雅思平台项目治理与词汇业务审查报告
> 状态：历史（2026-12-26 首轮审查存档，正文未改）
> 说明：本文件是当日第一轮审查报告，其中的门禁数字（581/324/check:openapi exit 1）是**审查当时**的红灯状态。
> 后续修复与复核结论见 [../project-governance/AUDIT-2026-12-26.md](../project-governance/AUDIT-2026-12-26.md) 与 `docs/project-management/PROJECT_STATUS.md`。
> 保留原因：问题取证与处理过程需要可追溯。

> 审查对象：`E:\桌面\雅思平台项目`
> 审查时间：2026-12-26（UTC+8）
> 仓库状态：分支 `feat/m1-2-practice-backend`，HEAD `d245a8f`，跟踪文件 **921** 个，工作区 **17 处未提交**（15 改 + 2 新增，均来自上一轮词汇 UI 精修）
> 审查依据：源码、Flyway 迁移、`contracts/openapi/platform.yaml`、真实运行容器与数据库、真实测试执行结果。**凡本文写“存在/不存在”，均已实测；凡推断，标注“推断”。**

---

## 0. 先回答你问的那件事

**项目治理报告不存在。** 按 `治理|审计|audit|report|review|检查` 全仓扫描，命中项全部是业务代码（`writing_reviews`、`VocabularyReport*`、`audit_logs`、题解里的 review 文案）和 mp3 文件，没有任何一份项目治理/审计类文档。`docs/README.md` 的文档地图里也没有这一项。

所以本文件就是**第一份治理报告**。

---

## 1. 门禁实测（这是最要紧的结论）

| 门禁 | 命令（实跑） | 结果 |
|---|---|---|
| 后端测试 | `mvnw.cmd -o -B test`（JAVA_HOME=`D:\JAVAJDK21`） | ✅ exit 0，**581 例 / 62 个测试类 / 0 失败** |
| 前端测试 | `corepack pnpm exec vitest run` | ✅ exit 0，**324 例 / 48 文件** 全通过 |
| 契约校验 | `corepack pnpm check:openapi` | ❌ **exit 1，3 个 error + 5 个 warning** |

**结论：`pnpm ci:check` 当前必然失败**——`scripts/ci-check.mjs` 第 54–56 行把 `check:openapi` 作为四步之一，而它已经红了。也就是说仓库现在处于“CI 必红”的状态，但 `collab/00-状态快照.md` 写的是「`check:openapi` valid（4 warning）」，`README.md` 写的是「redocly lint 通过（1 warning）」，`AGENTS.md` 写的是「基线 Java 141 例 / Web 12 文件 53 例」。**三份文档，三个互不相同的过期数字，没有一个对得上现在的实测。**

### 1.1 契约的 3 个 error（逐个定位到行）

| # | 位置 | 问题 | 真实原因 |
|---|---|---|---|
| 1 | `platform.yaml:10295` `VocabularyBook.newPerDay` | `struct` 规则报错 | 文件声明 `openapi: 3.1.0`（全文 244 处用 `type: [integer, 'null']`），这 3 处却用了 3.0 的 `nullable: true` 写法 |
| 2 | `platform.yaml:10301` `VocabularyBook.targetRetention` | 同上 | 同上 |
| 3 | `platform.yaml:4173` `POST /api/v1/vocabulary/books` 的 parameter `bookId` | `path-parameters-defined`：声明了 `in: path` 的 `bookId`，但路径里没有 `{bookId}` | **契约路径写错了**：代码实际是 `POST /api/v1/vocabulary/books/{bookId}`（`VocabularyController.java:256`），前端也这么调（`api/vocabulary.ts:300`） |

第 3 条不是笔误级别的瑕疵：它意味着**契约与实现、前端三者不一致**，而且这条错误被 lint 挡下来后没人回头修，说明“契约改了必须跑 check:openapi”这条规则在实际执行中已经断了。

5 个 warning 中有 4 个是 `no-ambiguous-paths`（`/vocabulary/{wordId}/review` 与 `/vocabulary/books/{bookId}` 这类同层路径的歧义），1 个是 examples 里用了 `VOCABULARY_FOLDER_NAME_TAKEN`、`VOCABULARY_FOLDER_NOT_FOUND` 这两个码——它们**真实存在于代码**（`VocabularyErrorCodes.java:14,15`），但**没进契约的 ErrorCode 枚举**，前端拿不到映射。

---

## 2. 目录与文件治理

### 2.1 项目根（仓库外）

| 项 | 事实 | 判定 |
|---|---|---|
| `ielts-platform/` | git 仓库，921 文件 | 正常 |
| `ielts-vocab-ui-polish/` | 上一轮交付目录（说明 + 32 张截图 + 5 个脚本） | 保留，建议后续并入 `docs/` 或归档 |
| `ielts-backup/` | 2 份 SQL：`pre_v32_20261225.sql`（10.5 MB）、`pre_v33_20261226.sql`（4.4 MB） | **不是重复文件**：两份都建 24 表、都不含 `vocab_answer_logs`；体积差 2 倍是 V32「只保留雅思词书」把 `vocab_words` 从 14,936 砍到 5,054 造成的。属于两个不同时点的有效备份，**不要删**；但也**不能直接还原出当前 25 表结构**（缺 V33 及之后的表），还原必须配合 `db-migrate` |
| `.idea/` | 游离的 IDEA 配置，含 `桌面.iml`、`modules.xml`、`workspace.xml` | **误生成**：模块名是“桌面”（Eclipse/IDEA 按外层文件夹名生成），且不在仓库内。属可删候选（不影响构建） |

### 2.2 仓库内：临时文件 / 缓存 / 本地残留

| 路径 | 事实 | 是否入库 | 判定 |
|---|---|---|---|
| `.compile.log` `.testcompile.log` `.vitest-1.log` `.vitest-2.log` | 4 个日志，共 14.5 KB，仓库根 | 未跟踪（`*.log` 已 ignore） | AI 跑测试留下的垃圾，**建议删** |
| `services/java/.idea/` | 7 个 IDEA 文件 | 未跟踪（`.idea/` 已 ignore） | 本地 IDE 残留，可删 |
| `services/java/tmp/` | 空目录 | 未跟踪 | 可删 |
| `apps/web/dist/`（35.5 MB / 78 文件）、`services/ai-service/{.venv,dist,.pytest_cache,.mypy_cache,.ruff_cache}`、`node_modules/` | 构建产物与虚拟环境 | 已 ignore | 正常，不用管 |
| `.codebuddy/` | **34 份** AI 任务卡（t29–t60），`git ls-files` 命中 **0** | 未跟踪（`.gitignore` 里明确写了 `.codebuddy/`） | AI 过程稿，不进仓库已正确；但**它仍是多轮 AI 互相覆盖的源头**——任务卡里写的规格（如 `PaperCard.vue`、`AdminPracticeCreateDialog.vue` 的交互）与现状早已脱节。建议移到仓库外归档 |
| `data/vocab-audio/` | 14,929 个 mp3 / **379.3 MB**，未入库 | 已 ignore | **部署依赖未版本化资产**：`compose.yaml:14` 把 `./data/vocab-audio` 只读挂进 web 容器。新机器 clone 下来首页音频全 404。唯一说明在 `tools/vocab-audio/README.md`，`README.md` 与 `docs/07` 都没提 |

### 2.3 精确重复文件（全仓 MD5 扫描，排除依赖/产物）

只有 2 组，且都是“Helm 又抄了一份 infra”：

| 重复对 | 说明 |
|---|---|
| `infra/helm/ielts-platform/files/mysql-init.sh` ≡ `infra/mysql/init/01-create-database-and-accounts.sh` | 字节一致，双份维护 |
| `infra/helm/ielts-platform/files/redis-start-secure.sh` ≡ `infra/redis/redis-start-secure.sh` | 字节一致，双份维护 |

现在是一致的，**但只要有人只改一边就会静默漂移**（Helm 部署出来的 MySQL 账号与本地 compose 不一致，是那种“上线才发现”的坑）。建议改成构建期拷贝或 Helm 直接引用 infra 源文件。

### 2.4 死代码：未被引用的组件与视图

这里严格按你的要求查了动态导入、路由懒加载、配置、测试引用，不是只看“有没有 import 语句”。

| 文件 | 引用情况 | 判定 |
|---|---|---|
| `apps/web/src/components/AdminPracticeCreateDialog.vue`（9.0 KB） | 全仓 `src` 内 **0 次**引用（含 `<component :is>`、测试、路由），只出现在 `.codebuddy/t31/t55` 任务卡的描述文字里 | **死组件**，可删 |
| `apps/web/src/components/PaperCard.vue`（8.5 KB） | 同上，0 次；`git log` 显示它最后一次被改是 `9880ffd`（T30–T37 整卷改造），之后被 `PaperCenterView` 取代 | **死组件**，可删 |
| `apps/web/src/views/admin/AdminPaperListView.vue` | 路由里**没有**它：`router/index.ts` 把 `/admin/papers` 重定向到 `/admin/content?tab=papers` | **死视图**，但被 `AdminPaperListView.spec.ts` 单独测着（4 处引用）→ 删视图要连 spec 一起删，否则测试红 |
| `apps/web/src/views/admin/AdminQuestionSetListView.vue` | 同理，`/admin/question-sets` 已重定向到 `/admin/content?tab=bank` | **死视图** + `AdminQuestionSetListView.spec.ts` 保护着它 |

后两个是本报告里最典型的“AI 改版留下的化石”：功能已经合并进 `AdminContentView`，老页面忘删，还各自养着一个测试文件，**让 324 个测试里有一小部分是专门保护死代码的**，测试数字因此虚高。

> 注意：`AccountStatusBadge.vue`、`CreateAccountDialog.vue`、`InitialPasswordPanel.vue` 也在 `views/admin/components/` 下、不被路由直接引用，但被 `AccountListView.vue` 正常引用，**不是死代码**——这正是“不能只看是否被路由引用”的例子。

### 2.5 依赖核查（未发现未使用依赖）

逐条核对 `apps/web/package.json` 的 4 个 dependencies + 12 个 devDependencies：`pinia`（`stores/auth.ts`）、`vue-router`（router）、`swagger-ui-dist`（`ApiDocsView` + `shims`）、`vue` 全部在用；devDeps 全部被 `vite.config.ts` / `eslint.config.js` / `tsconfig` / npm scripts 实际调用（`vue-tsc` 和 `prettier` 是 CLI，源码里搜不到属正常）。根 `package.json` 仅 `@redocly/cli`，被 `check:openapi` 使用。**结论：没有可删的依赖。**

### 2.6 未被任何文档/CI 引用的脚本

`scripts/kind/` 下 9 个脚本（`create-cluster/delete-cluster/deploy/install-tools/load-images/uninstall/upgrade-rollback/verify/common`）、`scripts/integration/{cross-service,mysql-flyway}.ps1`、`scripts/dev/paper-academic-1/*.json` 在全仓 Markdown 与 CI 配置中**没有一处提及**。

它们不是死代码（是 Kind 部署链路），但**没有任何文档告诉人怎么用**，`docs/07-DEV-ENVIRONMENT.md:349` 甚至写着「Kind、Helm 和 ACK **尚未实施**」，而 `README.md` 写「Kind + Helm 部署链路**验证**」、`infra/helm/` 里有 10 个模板——三处说法互斥。实测本机 **未安装 helm**，所以“已渲染/已验证”这句话目前**无法复现**。

### 2.7 同一功能多个实现（后端）

| 现象 | 证据 | 影响 |
|---|---|---|
| **题库/试卷管理员接口有两套** | `AdminQuestionSetController`（`/api/v1/admin/question-sets`，8 个操作）与 `AdminPracticeController`（`/api/v1/admin/practice/question-sets`，6 个操作）功能重叠 | 前端**同一批页面各调一半**：`AdminContentView.vue` 用 `adminQuestionSets` 列列表、却用 `adminPractice.getQuestionSet` 取详情；`ContentBankQuestionPickerDialog.vue` 两个模块同时 import，且 `adminQuestionSets.ts` 内部还硬编码了 `/v1/admin/practice/question-sets` 这个别家的前缀 |
| **词汇有两套学习引擎** | `VocabularyService`（stage 0–5 + `vocab_progress` 表 + `next_review_at`）与 `VocabularyStudyService`（FSRS + `vocab_reviews` 表）并存 | 见第 4 节，这是本轮最严重的业务问题 |
| **词汇有两条“创建词书”路径** | `POST /vocabulary/books/{bookId}`（加书并设计划）与 `PUT /vocabulary/books/{bookId}`（切换当前书）语义相邻，契约还把 POST 写成了 `/books` | 契约错、文档缺，见 1.1 |

---

## 3. 版本与配置漂移

镜像是**唯一一处**能看出“最新”的地方，其余全部落后：

| 位置 | web | business-api | gateway | ai-service | 判定 |
|---|---|---|---|---|---|
| `compose.yaml`（真实运行） | `m0-65` | `m0-39` | `m0-9` | `m0-9` | ✅ 唯一真相；实测容器 `ielts-platform-web-1` = `ielts-web:m0-65` |
| `infra/helm/ielts-platform/values.yaml` | `m0-8` | `m0-8` | `m0-8` | `m0-8` | ❌ 落后 57/31 个版本 |
| `scripts/kind/load-images.ps1` | `m0-8` | `m0-8` | `m0-8` | `m0-8` | ❌ 同上 |
| `docs/07-DEV-ENVIRONMENT.md:213,220,251` | 一处 `m0-8`、一处“当前 `m0-9`” | `m0-8` | — | — | ❌ 文档自相矛盾 |
| `README.md:152` | `m0-17` | `m0-15` | — | — | ❌ |

迁移版本口径四处不一致：实际 **V35**、`README.md` 说“当前 V14”又说“基线到 V23”、`collab/00` 说“到 V28”、`docs/04` 说“以 V12 迁移为准”。数据库实测 `flyway_schema_history` 最大版本 **35，全部 success**。

---

## 4. 词汇模块业务审查（实现 vs 产品逻辑）

已实现的部分做得不错：FSRS 调度（`FsrsScheduler`）、四种主动回忆题型、错词本「连续答对 2 次移出」、每日复习队列「同日种子打散」、每本词书一份计划（V35）——这些代码与 `collab/00` 的描述**一致**，实测也对得上。

但有三个真问题，其中第一个是**用户能直接看见的假数据**。

### P0：`/vocabulary/today` 与 `/vocabulary/progress` 还在读旧表，数字是死的

- 旧引擎（stage 模型）写 `vocab_progress`；FSRS 重写后，学习流水只写 `vocab_reviews`。**`vocab_progress` 现在是空表**（实测 `SELECT COUNT(*)` = **0**），而 `vocab_reviews` 有 52 行（测试账号 31 行：10 REVIEW + 21 LEARNING）。
- 但 `GET /api/v1/vocabulary/progress` 仍在查 `vocab_progress`，实测返回：

  ```json
  {"totalWords":5054,"learningCount":0,"masteredCount":0,"dueCount":0,"todayReviewedCount":0}
  ```

- 而 `GET /api/v1/vocabulary/stats`（FSRS 口径）对同一账号返回：`learned=31, mastered=0, dueToday=1, newToday=11, streakDays=2`。
- **两套数字都摆在前端同一个页面**：`VocabularyView.vue:475` 调 `getVocabularyStats()`（FSRS 口径，真数据），`:498` 又调 `getVocabularyProgress()`（旧表口径，恒 0），后者被 `:499` 写进 `reviewProgress`、再被 `:350-351` 算成「今日复习进度」的百分比。实测该账号 `todayReviewedCount=0 / dueCount=0`，于是**复习进度永远是 0%**，而旁边的统计卡片显示 `dueToday=1`。
- 同类问题：`/vocabulary/today` 的 `learnedCount` 同样取 `countStarted`（`vocab_progress`），实测恒为 **0**；`newCount` 取**全库** `vocab_words`（5,054，含 14 个不属于任何词书的种子词），而 `stats.totalWords` 是**当前词书**口径（5,040）——**同一屏两个“总数”差 14，没人解释得清**。

### P1：到期复习不分词书，与新词/词库的“按当前词书”口径混用

- `selectDueReviewWords` / `countDueReviews` 的 SQL **没有 `book_id` 过滤**（`VocabularyMapper.xml`），而 `selectNewStudyWords`、`countLibraryWords` 都按 `findEffectiveBookId` 过滤。
- 后果：换一本词书后，“今日待复习”仍是旧词书的词，而“词库总词数/未学”立刻切到新书。学生看到的是“新书 60 词，待复习 200 个”。
- 附带一个统计口径的坑：`getStats()` 里 `notStarted = max(0, totalWords - learned) + storedNew`，`totalWords` 按当前书、`learned` 跨全部书——换书后这个减法会被 `max(0, …)` 吞掉，`未开始` 直接归零。

### P1：`newPerDay` 同时当“每日新词上限”和“队列总长度上限”

```java
// VocabularyStudyService.getQueue
int limit = normalizeQueueLimit(rawLimit, settings.newPerDay());      // 队列总长 = 每日新词目标
List<...> dueRows = repository.findDueReviewWords(userId, now, limit);
int remaining = limit - dueRows.size();                                // 到期复习先吃掉名额
...
int availableNew = Math.max(0, settings.newPerDay() - newToday);
int newLimit = Math.min(remaining, availableNew);
```

学生把“每天新词 20”设成 20、当天有 20 个词到期时，`remaining = 0` → **一个新词都学不到**。产品语义“每天新学 20 个”和实现“今天总共只发 20 张卡”是两件事。实测账号当前 `dueCount=1, newPerDay=20, newToday=11` → 队列 10 张（1 复习 + 9 新），正好卡在 `min(19, 9)` 上，属于“还没炸但逻辑已经不对”。

### P1：单词卡（FLASHCARD）把所有作答记成答对，污染正确率

`VocabularyView.vue:692`：

```ts
const answerRating = computed<FsrsRating>(() =>
  currentMode.value === 'FLASHCARD' || selectedCorrect.value ? 'GOOD' : 'AGAIN')
```

单词卡是自评卡，**永远发 `GOOD`**，而 `answer()` 会把 `rating != AGAIN` 记成 `correct=true` 写进 `vocab_answer_logs`，周报/月报的“正确率”就按它算。用单词卡翻一遍卡，正确率就是 100%。学习周报里这个指标目前**不可信**。

### P2：三个小口径问题

| 问题 | 证据 |
|---|---|
| 掌握阈值 21 天写了两遍 | `VocabularyStudyService.MASTERY_STABILITY_DAYS = 21.0` 与 `VocabularyMapper.xml` 里 `r.stability >= 21` 硬编码字面量，改一个不会改另一个 |
| 生词本“阶段”字段恒为 0 | 生词本 SQL `LEFT JOIN vocab_progress p`（空表），接口实测所有词 `stage: 0`，前端阶段筛选/展示等于摆设 |
| 报告跨词书统计 | `VocabularyInsightMapper.xml` 无 `book_id` 条件，但 `stats` 按当前书——同一账号两处“总词数”不同源 |

### 与产品文档的冲突

`docs/01-PROJECT-CHARTER.md` 词汇用户故事写「我可以**收藏、加入生词本**、标记熟悉程度」，`collab/00` 与实现已经改成「生词本**只收收藏**的词，不再有独立“加入生词本”动作」。产品语义变了，**01 没改**。同理 `docs/05 §4.6` 列的 `POST /api/v1/vocabulary/{id}/favorite`、`GET /api/v1/vocabulary/review-due` 这两个接口**不存在**，真实接口是 `POST /vocabulary/favorites`（body 传 wordId）和 `GET /vocabulary/today`。

---

## 5. 文档逐份核对（35 份入库 Markdown）

方法：对每份文档抽取其中的 `/api/v1/**` 路径、`V**` 迁移号、`m0-*` 镜像 tag、`*.md` 相对链接、`.java/.vue/.sql` 路径，逐条对源码/迁移/契约/磁盘验证。**69 份 md 中 34 份在 `.codebuddy/`（未入库，AI 过程稿），实际核对 35 份。**

相对链接：**0 处断链**（这一点做得比大多数项目好）。

| 文档 | 自报状态 | 实际 | 具体错误 |
|---|---|---|---|
| `README.md` | 现状页 | **严重过期** | ①「Flyway 当前 V14」→ 实为 V35；②「M1-3 起（AI 评分/录音/写作批改）未开始」→ `writing/` 模块 14 个类 + `writing_reviews` 表 + 2 个前端视图 + 5 个测试类已存在；③「尚未实现：听力音频、写作批改、错题本」→ 三者都做了；④门禁「Java 420 / Web 30 文件 187 / V23 / m0-17」→ 实测 581 / 48 文件 324 / V35 / m0-65；⑤「已实现」清单里完全没有词汇模块（19 个 Controller 里最大的一个）；⑥技术栈表 Spring Boot 4.2.0、Security 7.2.0 未与 pom 核对——**pom 实际就是 4.2.0 / 7.2.0，这项是对的**，但 Python `0.165.x`、Node `24.19.0` 等混着 `x` 写，等于没锁 |
| `AGENTS.md` | 协作唯一入口 | **规则与现实脱节** | ①§5 迁移分段表写「V10–V19 身份（当前到 V11）／V20–V29 词汇／V30–V39 练习／V40–V49 写作」，实际 V20–V35 里练习、写作、词汇、运营、素材混着用（V21 写作、V22 词汇收藏、V24 运维、V26 素材、V27–V35 词汇）；②§10「当前里程碑 M1-1 收尾，基线 141 例 / 53 例」→ 已到 M1-2 之后 20 多个任务；③§11「只有 STUDENT 与 ADMIN 两种角色」→ 事实上有 **OPS**（`UserRole.java` 三值、`/api/v1/ops/**`、库里 1 个 OPS 账号） |
| `docs/README.md` | 文档导航 | 状态标注失真 | 把 `04-DATABASE-DESIGN.md` 标成「**有效**（以 V12 迁移为准）」——它是全 docs 里最过时的一份；把 `05` 标成「冻结」，但 `05 §4.6` 自己列着一堆“规划中”的接口，其中 10 个是不存在的路径 |
| `docs/01-PROJECT-CHARTER.md` | 规划 | 部分失真 | 角色只写 STUDENT/ADMIN（漏 OPS）；写作故事写「提交后返回任务 ID，页面显示处理中，异步 AI 批改」——实现是**同步规则引擎** `RuleBasedWritingReviewer`（3.0–8.0 分，无异步任务、无 AI provider），`writing/submissions`、`ai-tasks` 接口都不存在 |
| `docs/03-ARCHITECTURE.md` | 有效 | **架构图与代码不符** | 图里有 `Outbox Publisher -> RocketMQ -> Python AI Worker`、`/internal/v1/**`、`OSS`、`ACK/ACR`——代码里**没有 MQ、没有 outbox 表、没有对 AI 服务的调用**（实测 `services/ai-service` 只有 8 个 py 文件：`main/health/metrics/settings/structured_logging/request_id`，`README` 也自认“不访问 MySQL/Redis/RocketMQ/Java API/任何 AI provider”）。文件存储实际是本地卷 `uploads:/data/uploads` + `/media/**`（`MediaController`），不是 OSS |
| `docs/04-DATABASE-DESIGN.md` | 有效 | **最过时的一份** | 只写 V10–V12 的 8 张表；把 `learning_goals`、`vocabulary_items`、`user_vocabulary`、`writing_submissions`、`ai_tasks`、`ai_reports`、`outbox_events`、`notifications` 全列在「规划中的实体（**未创建**）」——实际已建 25 张表，其中 `learning_goals`、`writing_reviews`、`vocab_words`、`vocab_progress` 早在库里；**表名也对不上**（规划写 `vocabulary_items`/`user_vocabulary`，实际是 `vocab_words`/`vocab_progress`）；索引基线只到 V12，另 13 张表的索引一条没记 |
| `docs/05-API-CONTRACTS.md` | **冻结** | 冻结页与契约本身不一致 | ①「当前受保护接口为 logout 与 /me」→ 实际 103 个操作里绝大多数受保护；②§4.6 列的 **12 条路径在代码里不存在**：`GET /practice/question-sets/{id}`、`POST /vocabulary/{id}/favorite`、`DELETE /vocabulary/{id}/favorite`、`GET /vocabulary/review-due`、`POST /vocabulary/reviews`、`GET /vocabulary`、`POST /writing/submissions`、`GET/POST /writing/submissions/{id}`、`GET /ai-tasks/{taskId}`、`GET /writing/reports/{reportId}`、`GET /learning/dashboard`、`PUT|GET /learning/goals`——却和“已实现”的条目混排在同一节；③错误码枚举缺 `VOCABULARY_FOLDER_*`、`VOCABULARY_WORD_NOT_FOUND`、`VOCABULARY_RATING_INVALID`、`VOCABULARY_STUDY_MODE_INVALID`、`ADMIN_VOCAB_TAG_*`、`ADMIN_VOCAB_BOOK_*`（代码里真实在抛）——这正是 lint 5 个 warning 的来源；④§7 给的校验命令目录写的是 `E:\桌面\ielts-platform`，真实路径是 `E:\桌面\雅思平台项目\ielts-platform` |
| `docs/06-SECURITY.md` | 有效 | 角色模型错了 | 「角色只有两个：STUDENT、ADMIN」+「管理员数据访问四道闸」——OPS 角色及其 `/api/v1/ops/**` 访问控制整份文档没有。安全文档漏一个角色等于漏一整套权限边界 |
| `docs/07-DEV-ENVIRONMENT.md` | 有效 | 版本与状态双错 | ①镜像 tag `m0-8` 与「当前 m0-9」自相矛盾，真实 m0-65/m0-39；②`:349`「Kind、Helm 和 ACK 尚未实施」与 `infra/helm/`（10 模板）、`scripts/kind/`（9 脚本）、README「已验证」冲突；③没有一处提到 `data/vocab-audio`（379 MB 未版本化资产），照这份文档起环境，音频 404 |
| `docs/08-ALIYUN-DEPLOYMENT.md` | 规划 | 可接受 | 规划稿，与代码无冲突；但引用的镜像 tag 与 `docs/07` 一样是旧的 |
| `docs/09-ASYNC-AI-WORKFLOWS.md` | 规划 | 可接受 | 全为未实现设计（RocketMQ/outbox），与 `03` 的图属于同一套“想象中的架构”，建议在两处都加“未实现”水印 |
| `docs/11-ROADMAP.md` | 规划 | 阶段判定过期 | 「M1 身份、角色与管理后台（进行中）」「M2 学习核心功能」——实际 M2 已交付大半（练习四技能、词汇 FSRS、写作批改、仪表盘、目标），M3「AI 写作批改」也已有一个规则引擎版本 |
| `docs/paper-package-format.md` | 有效（T58） | **准确** | `formatVersion: 1` 与 `AdminPaperService:885` 的 `!= FORMAT_VERSION` 校验一致，示例字段与 `AdminPaperPackageDto` 对得上。这是少数几份“照着写就能用”的文档 |
| `docs/adr/0001–0007` | 冻结 | 基本准确 | 0006/0007（持久层边界、分层与索引基线）与代码一致（`JdbcTemplate` 确实只剩 refresh_tokens/audit_logs/健康探针）；0001「单仓 + 网关」、0003「HS256」、0004「条件 UPDATE + 409」均可在代码中验证。**0002（服务通信与数据归属）里的 `/internal/v1/**` 从未实现**，应标 Superseded 或加“未落地”说明 |
| `docs/backlog/board.md` | 「唯一状态源」 | **失效** | 最大任务号 **T49**，而 `collab/00` 已记到 T63、代码里有 T50–T63 的全部产物（运维端、账号安全、素材、试卷包、词汇 FSRS、生词本分类）。`README` 和 `AGENTS` 都把它写成“任务状态唯一源”——等于把一个落后 14 个任务的文件指为唯一真相 |
| `docs/backlog/M1-1-auth.md` | 任务卡 | 历史 | 内容停在 M1-1，无冲突，属归档 |
| `docs/milestones/M0-历史存档.md` | 历史存档 | **符合定位** | 152 KB 的 M0 验收报告合并件，明确“只读、可能包含与现状矛盾的内容”，`docs/README` 也这么标注。**不建议删，也不建议当现状读** |
| `collab/00-状态快照.md` | 「只有这里是当前时态」 | **过期约 7 个迁移 + 2 轮迭代** | ①仓库路径写 `E:\桌面\ielts-platform`（真实 `E:\桌面\雅思平台项目\ielts-platform`）；②「数据库到 V28」→ V35；③「镜像 m0-27 / m0-35」→ m0-39 / m0-65；④「Java 533 例 / 前端 40 文件 253 例 / check:openapi valid」→ 581 / 48 文件 324 / **check:openapi 失败**；⑤契约「73 路径 / 264 schema」→ 81 路径 / 103 操作；⑥§二 里 T63 之后整轮 UI 精修（T64 前后）没有记录；⑦第 54 行与第 58 行是**同一段「走查修复 11 处」重复贴了两遍**（一条挂 DONE、一条挂 FIXED） |
| `collab/01-决策台账.md` | 过程决策 | 可用 | D1–D23 与代码一致（例如 D23「暂不引入乐观锁」对应条件 UPDATE + 唯一键）；引用的 `m0-8` 仅为举例，可接受 |
| `collab/03-ChatGPT评审台账.md` | 历史评审 | 可用 | 无冲突 |
| `collab/05-协作流程手册.md` | 流程 | 部分过期 | §1「项目现在是什么状态」是早期快照（“毛坯房”）；:155 的迁移分段与 `AGENTS.md` 同款过期；:503/:507 用 `m0-8` 举例 |
| `collab/README.md` | 索引 | 可用 | — |
| `tools/vocab-audio/README.md` | 工具说明 | **准确** | 正确描述了 14,936 词音频的抓取、挂载路径 `/audio/uk/<slug>.mp3`、`vocab_words.audio_uk_url`、以及 6 个抓取失败的词。建议把它的“怎么拿到音频”链接进 `docs/07` |
| `tools/wordbook-import/README.md` | 工具说明 | 可用 | 与 `extract.mjs`/`import.sql` 对得上 |
| `services/ai-service/README.md` | 服务说明 | **准确且诚实** | 明写“只有健康检查，不连任何外部依赖”。问题不在它，在 `03` 把它画成了带 AI provider 的完整服务 |
| `.github/pull_request_template.md` | 模板 | 可用 | — |
| `THIRD_PARTY_NOTICES.md` | 合规 | 可用 | — |

### 文档问题的模式总结

不是“某一份写错了”，而是**三种系统性失真**：

1. **里程碑快照型失真**：`README`/`AGENTS`/`collab/00`/`docs/07`/`board.md` 都停留在不同时点的“当前状态”，各自过期 1–3 个月，且互相矛盾（迁移版本有 V14/V23/V28/V35 四种说法，镜像 tag 有 m0-8/m0-9/m0-15/m0-17/m0-27/m0-35/m0-39/m0-65 八种说法）。
2. **想象架构型失真**：`03`/`09`/`01` 写的是目标架构（RocketMQ、OSS、异步 AI 批改、AI 导师），但**没有“未实现”标记**，与 `生成检查`（第 1 节）里的实测形成硬冲突。这类文档最危险——AI agent 读它会照着写 outbox 表。
3. **状态标签失效**：`docs/README` 的“有效/冻结/规划”三分法设计得很好，但**标注本身是错的**（04 标“有效”其实最旧，05 标“冻结”却含 10 条不存在的路径），标签因此失去了筛选作用。

---

## 6. 数据库与迁移

| 项 | 实测 | 说明 |
|---|---|---|
| 表数 | **25** | 与迁移 `CREATE TABLE` 集合完全一致，无幽灵表、无缺失表 |
| 迁移版本 | V1, V10–V17, **V20–V35**（共 25 个文件，全部 applied success） | **V18、V19 缺号且全仓无任何说明** |
| 索引 | 只到 V13 有索引基线文档 | V14–V35 新增表的索引没有文档记录（`docs/04 §5` 停更） |
| 数据迁移混入业务 DML | `V34__enrich_vocabulary_examples_from_word_atlas.sql` = **1,042,389 B（1 MB）**，建了临时表 `tmp_word_atlas_enrichment` 再 UPDATE 例句 | 1 MB 的 DML 放进 Flyway，意味着每次空库重建都要跑这坨；且临时表被永久创建。建议改为独立数据脚本 + 幂等导入 |
| 未版本化资产 | `data/vocab-audio` 379 MB 不进仓库，但 compose 运行时挂载 | 部署可复现性缺口（见 2.2） |
| 备份 | `ielts-backup/` 两份 pre-V32/pre-V33 快照，均 24 表 | 见 2.1；**都不含 V33 的 `vocab_answer_logs`** |

---

## 7. 处置建议（按“能不能马上动手”分三档）

### A. 建议立即修（都是确定性缺陷，改动小、收益高）

1. **修契约 3 个 error**：`POST /vocabulary/books` → `/vocabulary/books/{bookId}`；`newPerDay`/`targetRetention` 的 `nullable: true` 改成 3.1 语法 `type: [integer, 'null']`；把 `VOCABULARY_FOLDER_*` 等 5 个真实错误码补进枚举。**目标：`check:openapi` 回到 exit 0**，否则 CI 永远红。
2. **修词汇页的假数据**：`/vocabulary/progress` 与 `/vocabulary/today` 要么切到 `vocab_reviews`，要么下线并从 `VocabularyView.vue` 移除调用（`getVocabularyProgress` 只有这一处引用，删除成本极低）。
3. **更新 4 处“当前状态”数字**：`collab/00`、`README §八`、`AGENTS §10`、`docs/07` 的镜像 tag 与测试基线，改成 V35 / m0-65 / m0-39 / 581 / 324。

### B. 需要你拍板的（涉及删文件/改产品语义，我不擅自动手）

4. **删 4 个死前端文件**：`AdminPracticeCreateDialog.vue`、`PaperCard.vue`（0 引用）+ `AdminPaperListView.vue`/`AdminQuestionSetListView.vue` 连同各自 spec（2 个视图已无路由）。删完前端测试数会降，这是好事，但会动到“324”这个数字。
5. **处理 4 个 `.log`、`services/java/tmp`、`services/java/.idea`、游离的根 `.idea`、`.codebuddy/`（34 份任务卡）**：都是本地残留/过程稿，删了不影响构建。**`.codebuddy/` 建议先移到仓库外留档再删**，因为里面有 T29–T60 的规格描述。
6. **两套管理员题库接口收敛成一套**（`/admin/question-sets` vs `/admin/practice/question-sets`）：保留哪套要定，涉及改前端 3 个文件 + 契约 + 测试。
7. **产品语义两处对齐**：
   - 词汇「生词本只收收藏」要不要正式写进 `docs/01`（现在 01 还写着“加入生词本”是独立动作）；
   - 写作「规则引擎同步打分」要不要写进 `docs/01` 并把 `03/09` 的异步 AI 批改标成“未实现/已改道”。
8. **`data/vocab-audio`（379 MB）怎么办**：A) 继续仓库外放置 + 在 `docs/07` 写清获取步骤；B) 传对象存储/网盘并给下载脚本；C) 入库 Git LFS。

### C. 技术债（可排期）

9. `infra/helm/values.yaml` 与 `scripts/kind/load-images.ps1` 的 4 个 tag 对齐 compose；本机没装 helm，“Helm 已验证”这句话要么补 CI 渲染校验，要么从 README 删掉。
10. 掌握阈值 21 天从 Java 常量下发到 SQL（或反之），消掉双写。
11. `V34` 的 1 MB DML 拆出迁移；补一句 V18/V19 缺号的原因。
12. 冒烟脚本 `scripts/e2e/smoke.ps1` 只覆盖 6 类接口（admin students、admin practice question-sets、practice 学员链路），词汇/写作/运维/素材/账号/试卷全没覆盖；`README` 写的“30 项”是准确数字，但应标注覆盖范围。
13. `docs/03`/`09` 的 RocketMQ/OSS/`/internal/v1/**` 加“未实现”水印；`docs/04` 按 25 表重写（工作量大，但它是 `docs/README` 标着“有效”的文档，不改就会持续误导 agent）。

---

## 8. 复现本次结论的命令

```powershell
# 后端测试
$env:JAVA_HOME='D:\JAVAJDK21'
cd E:\桌面\雅思平台项目\ielts-platform\services\java
.\mvnw.cmd -o -B test          # exit 0，581 例

# 前端测试
$env:CI='true'
cd E:\桌面\雅思平台项目\ielts-platform\apps\web
corepack pnpm exec vitest run   # exit 0，324 例 / 48 文件

# 契约校验（当前会失败）
cd E:\桌面\雅思平台项目\ielts-platform
corepack pnpm check:openapi     # exit 1，3 error / 5 warning

# 路由与接口对照
#   后端：grep -R "@RequestMapping\|@GetMapping\|@PostMapping" services/java/business-api/src/main/java
#   契约：contracts/openapi/platform.yaml（81 路径 / 103 操作）

# 数据库事实
$mp=(Get-Content secrets\mysql_root_password -Raw).Trim()
docker exec -e MYSQL_PWD=$mp ielts-platform-mysql-1 mysql -uroot -N -e "USE ielts_platform; SHOW TABLES;"          # 25 张
docker exec -e MYSQL_PWD=$mp ielts-platform-mysql-1 mysql -uroot -N -e "USE ielts_platform; SELECT COUNT(*) FROM vocab_progress; SELECT COUNT(*) FROM vocab_reviews;"  # 0 / 52

# 词汇页假数据（真实 HTTP）
curl -s -X POST http://127.0.0.1:5173/api/v1/auth/login -H "Content-Type: application/json" -d '{"email":"ui.check.1225@example.com","password":"UiCheck!2026Pass"}'
curl -s http://127.0.0.1:5173/api/v1/vocabulary/progress -H "Authorization: Bearer <token>"   # 全 0
curl -s http://127.0.0.1:5173/api/v1/vocabulary/stats    -H "Authorization: Bearer <token>"   # learned=31
```

---

## 9. 本次审查的边界（没做的事，先说清）

- **没有改任何代码/文档**：本轮只做审查。你原话是“检查完来汇报工作”，B 档事项需要你点头。
- **没跑 `pnpm ci:check` 全流程**（它会跑 web 全量 check + java verify + python + openapi，几分钟）：已分别实跑 java test（绿）、vitest（绿）、check:openapi（红），而 `ci-check.mjs:54-56` 确认包含 openapi 这一步，因此“ci:check 必红”是推理结论而非实跑结论。
- **Helm chart 未渲染验证**：本机没有 helm，无法 `helm template`；只核对了文件结构与 values 里的 tag。
- **`services/ai-service` 的 pytest/ruff/mypy 未跑**（它与业务代码零耦合，`README` 自述为桩）。
- **`.codebuddy/` 34 份任务卡未逐份比对**：它们未入库、且明确是 AI 过程稿，只在查找死组件引用时读过 t31/t34/t55 的相关段落。
- 未做渗透测试、未做压力测试、未审 `k8s` 原生清单（仓库里只有 kind 配置 + helm chart，没有 raw manifests）。

---

## 10. 修复后复验（同日收尾，覆盖第 1 节的门禁数字）

本报告第 1 节记录的是**审查当时的红灯状态**，保留作为问题证据。以下为同日按 A+B 档修复后的实测结果，第 1、2、3 节的数字以此节为准：

| 门禁 | 审查时 | 修复后（实测） |
|---|---|---|
| 后端测试 | 581 例 / 0 失败 | **595 例 / 62 个测试类 / 0 失败** |
| 前端测试 | 324 例 / 48 文件 | **328 例 / 46 文件**（删掉 4 个死组件后文件数下降、用例净增） |
| `check:openapi` | exit 1（3 error + 5 warning） | **exit 0**（仅 3 条历史 `no-ambiguous-paths` 警告） |
| 业务验收 | 无 | `scripts/e2e/vocabulary-books.ps1` **43 项断言全通过** |
| 迁移 / 镜像 | V35 / m0-65、m0-39 | **V36 / `ielts-web:m0-69`、`ielts-business-api:m0-45`**（compose、helm、kind 脚本、docs/07 已同步） |

对应已落地项：

1. **契约 3 个 error 全部修掉**：`POST /vocabulary/books` → `PUT /vocabulary/books`（覆盖式选择，空集合即全部取消）；`newPerDay` / `targetRetention` 改 3.1 语法 `type: [integer,'null']`；`VOCABULARY_FOLDER_*` 等 5 个真实错误码补进枚举，另加 `BOOK_REQUIRED` / `BOOK_EMPTY` / `PLAN_INVALID`。
2. **4 个死前端文件 + 各自 spec 已 `git rm`**：`AdminPracticeCreateDialog.vue`、`PaperCard.vue`、`AdminPaperListView.vue`、`AdminQuestionSetListView.vue`；连带 `VocabularyBookSelect.vue` 及其 spec（新词书页取代）。
3. **临时文件清理**：根下的 4 个 `.log`、`services/java/tmp`、`services/java/.idea` 已删；根 `.idea/` 与仓库 `.codebuddy/`（34 份任务卡）移入 `E:\桌面\雅思平台项目\_archive-2026-12-26\`；`apps/web/vite.local.config.ts`（自述“交付前删除”）已删；散落的 `_tmp-*.log` / `_tmp-shot` / `_tmp-assets` / `_tmp-yaml` 已清，只保留 `_tmp-docker\Dockerfile`（离线打镜像用，已在 docs/07 说明）。
4. **词汇 P0 已从根上修掉**：不是把 `/progress` 改读新表就完事，而是重做了「必须选词书才能学」的业务链路，详见 `词书选择业务交付说明-2026-12-26.md`。
5. **两套题库接口收敛（部分）**：前端删掉 `listQuestionSets` / `createQuestionSet` / `adminQuestionSetApi` 等未使用导出，旧路径常量改名 `LEGACY_QUESTION_SETS_PATH` 并注释用途；契约给 5 个旧 operation 打 `deprecated: true`。**未合并 DAO**，历史兼容保留。
6. **文档数字已回写**：`README.md`、`docs/07`、`collab/00-状态快照.md`、`docs/backlog/board.md`、helm `values.yaml`、`scripts/kind/load-images.ps1` 与实测一致；`docs/04-DATABASE-DESIGN.md`（V36 新列）、`docs/05-API-CONTRACTS.md`（新接口）已同步。