# TASK REGISTRY — 任务登记表（唯一状态源）

> 状态：有效
> 依据：每行「证据」列必须能在仓库里指到文件/命令；写不出证据的行不得标 DONE
> 最后核对：2026-12-27
> 状态词：`TODO` / `IN_PROGRESS` / `REVIEW` / `BLOCKED` / `DONE`（与 `SOURCE_OF_TRUTH.md` §3 对应）

## 1. 进行中与待办

| ID | 任务 | 模块 | 目标 | 修改范围 | 验收条件 | 状态 | 证据 |
|---|---|---|---|---|---|---|---|
| T71 | 学员自建词书 | vocabulary | 学员可创建/重命名/删除自己的词书并加词 | `vocabulary` 包 + `VocabularyBooksView` + 契约 + `V37` | 建书后能选中学、能与预设书隔离、删书不毁历史 | DONE | V37 唯一键 `uk_vocab_books_owner_name` + 6 个端点（`/vocabulary/custom-books*`）+ 契约 5 path/5 schema；`VocabularyCustomBookServiceTest` 11 例 + `VocabularyAuthorizationTest` 增 1 例 + `VocabularyMapperXmlBindingTest` 3 例；前端 5 例；`vocabulary-books.ps1` 67/67 PASS（含 T71 24 项）；详见 `docs/project-governance/deliveries/2026-12-26-t71-custom-books.md` |
| T72 | 词书选择软删除 | vocabulary | 取消选择保留原计划，重选不回落默认 15/200 | `V39` 给 `vocab_settings` 加 `deselected_at` + 索引；`deselectBooksExcept` / `removeBook` 改 UPDATE；5 处读取加 `deselected_at IS NULL`；新增 `reactivateSettings` 恢复归档计划 | 取消→重选后计划数字不变 | DONE | `V39__vocab_settings_soft_deselect.sql`（Flyway `now at version v39`，`deselected_at` + `idx_vocab_settings_user_selected` 实测存在）；`selectBooks`/`addBook` 先 `reactivateSettings` 再决定是否写默认值；Java **538 例**（519+19，含新增 `reselectArchivedBookKeepsOriginalPlan`）、web 335、`check:openapi` 0；e2e `vocabulary-books.ps1` **70/70**（新增 T72 三条：取消前 30 / 取消后 selected=false / 重选仍 30）；镜像 `ielts-business-api:m0-54` |
| T79 | 旧词汇 SRS 端点下线 | vocabulary | `/today`、`/{wordId}/review`、`/progress` 三个写/读旧表接口退役 | 三步全做完：契约/控制器/服务/mapper 语句/domain+DTO 类删除；`V38` DROP `vocab_progress`；前端 stage 假功能删除 | 契约无这三个 path，前端无调用，实测三端点 404，`vocab_progress` 表不存在 | DONE | `platform.yaml` 13535→13181 行、path 87→84；删除 7 个类 + 11 个仓储/mapper 方法；`V38__drop_legacy_vocab_progress.sql`；执行前 `COUNT(*)=0`、全量 dump `_local/db-backups/ielts_platform_pre_v38_20261227.sql`（7,918,210 B，SHA-256 `FD1A4C70…A97968`）；Flyway `now at version v38`、业务表 25→24；实测 `/today` `/progress` `POST /{id}/review` 全 404、`/notebook` 200；Java **537 例**（518+19）、Web **46 文件/335 例**、`check:openapi` exit 0、`ci:check` PASS、`smoke` 30/30、`vocabulary-books` 67/67、`vocabulary-notebook` 9/9、`writing-review` 19/19、`check-project.ps1` ERROR 0；镜像 `m0-53`/`m0-75` 已部署 6 容器 healthy |
| T80 | 仪表盘今日词汇数失真 | dashboard | 今日已背词数按 `vocab_reviews` 统计 | `mappers/dashboard/DashboardMapper.xml` | 与 `/vocabulary/stats` 今日复习数一致 | DONE | SQL 改 `vocab_reviews.last_review_at`；`mvnw -o -B test` 全绿（见 §3） |
| T81 | Python 门禁落地 | tooling | `ruff/mypy/pytest` 能在本机与 CI 实跑 | 根 `package.json` 的 `check:python` 改用 `python -m …` | `pnpm check:python` exit 0 | DONE | 2026-12-26 实跑：ruff 通过 / 12 文件格式正确 / mypy 8 文件无问题 / pytest 13 通过；`ci:check` 中 Python 段 PASS |
| T82 | 架构文档拆「现状/目标」 | docs | `03-ARCHITECTURE` 不再把 RocketMQ/OSS/ACK 写成现状 | `docs/03-ARCHITECTURE.md` | 现状节只写真实组件，规划节标 `规划` | DONE | `docs/03` §2/§3 已分层标注 |
| T83 | 镜像 tag 十字对齐 | infra | 让「跑的镜像」等于「提交的代码」 | `compose.yaml`、helm values、`scripts/kind/load-images.ps1`、`docs/07` | 四处 tag 一致且能起 | DONE | 重建 `ielts-business-api:m0-46`（jar 内已含 `vocab_reviews` 版 mapper）+ `ielts-web:m0-70`，四处 tag 同步，6 容器 healthy；gateway/ai 保持 `m0-9`，核对后确认其内容已最新（源码最后改动日 = 镜像创建日），属命名差异不属内容落后 |
| T84 | 练习题库接口收敛 | practice | 旧 `/v1/admin/practice/question-sets` 与 `/v1/admin/question-sets` 合并为一套 | 删 `AdminPractice*` 整链、补 `GET /admin/question-sets/{id}/questions` 与单题 GET、前端换 `adminQuestionSets.ts` | 前端只留一套、契约无旧 path、`check:openapi` 无新增 error | DONE | 后端删 17 文件（控制器/服务/仓储/mapper XML/8 DTO/2 测试/`AdminQuestionSetRow`）、新增 `AdminQuestionListDataDto` + 2 个只读端点 + `QUESTION_LAST_ONE` 兼容；前端删 `api/adminPractice.ts`、重写 `utils/practiceAdmin.ts` 为结构化 content/answer、2 个视图 + 2 个组件 + 2 份 spec 迁移；契约删 5 旧 path + 8 旧 schema + 3 未用请求体；`smoke.ps1` 第 9 段改新接口；`seed-drills.mjs` 改结构化写入并加标题幂等（重跑 skip 4）；实测 Java 543 例、Web 333 例、冒烟 30/30、词书 e2e 67/67、6 容器 healthy；详见 `docs/project-governance/deliveries/2026-12-26-t84-question-set-consolidation.md` |
| T85 | 写作批改接 AI 服务（Step 1） | writing / ai-service | 作文批改从「只有 Java 规则」变成「可选 AI 服务 + 规则兜底」，模型/服务不可用不阻塞提交 | `services/ai-service/src/ai_service/writing/**` + `api/writing.py`；`business.writing` 的 `WritingReviewProvider` / `AiServiceWritingReviewer` / `DegradingWritingReviewer` / `WritingProviderConfiguration` / `writing.worker` | 模型不可用时不阻塞、恢复后可完成；`model_id` 不谎报来源 | DONE | ai-service 新增 `POST /v1/writing/review`（确定性启发式：词数/段落/衔接词/TTR/常见错误表，`LIMITATIONS_NOTE` 声明非官方分数）+ 4 例 pytest；Java 新增 `WritingReviewOutcome(report, modelId)`、`runReview` 端口、`AiServiceWritingReviewer`（RestClient，超时/非 2xx/空 body 一律失败）、`DegradingWritingReviewer`（`@Primary`，AI→规则，降级记 `rule-based-v1-fallback`）、`WritingProviderConfiguration`（`app.writing.ai.enabled=true` 才注册）；worker 改 `runReview` 并把真实 `modelId` 写库；测试 +9 例（HTTP 桩映射/500/空 criteria/超时/modelId + 降级 4 例）；实跑 Java **552 例 0 失败**、`check:python` exit 0（pytest 17）、ruff/mypy 全绿；**默认关闭**；镜像与容器内联调见 T88；详见 `docs/project-governance/deliveries/2026-12-26-t85-writing-ai-review.md` |
| T88 | 启用 AI 批改联调与镜像对齐 | writing / infra | 让 T85 的链路真正跑在容器里，并验证三种引擎分支 | 重建 `ielts-ai-service:m0-10`、`ielts-business-api:m0-50`；`compose.yaml` 加 `APP_WRITING_AI_ENABLED`（默认 false）与 `APP_WRITING_AI_BASE_URL`；`business-api` 增加 `ai-network`；helm values / `load-images.ps1` / `docs/07` 同步 tag | 开启后提交作文得到 `model_id=ai-service-heuristic-v1`；停 ai-service 后仍能完成且记 `rule-based-v1-fallback`；关闭时仍是 `rule-based-v1` | DONE | 镜像 `m0-10`（含 `/v1/writing/review`，`app.openapi()` paths 已验）与 `m0-50`（jar md5 与宿主一致、含 `AiServiceWritingReviewer.class`）；`docker compose up -d` 后 6 容器 healthy；容器内 `business-api → ai-service:8000` readiness 通、直接 POST 得到报告；真实链路三分支实测：默认关闭 → `rule-based-v1`、`APP_WRITING_AI_ENABLED=true` → `ai-service-heuristic-v1`、停掉 ai-service → `rule-based-v1-fallback` + WARN `writing_ai_review_failed_fallback_to_rules`（Connect timed out），随后恢复默认关闭；验证用的 4 条 `writing_reviews` 已删；**未开生产开关**，是否让学员看到 AI 分值仍需产品决定 |
| T86 | 前端未用导出清理 | web | 清 `api/` 里无调用方的函数与聚合对象 | `apps/web/src/api/**` | `check-project.ps1` 的未用导出报告为空 | DONE | 删 7 个无用聚合对象 + `vocabulary.ts` 里 7 个无调用方函数（连带 5 个类型导入、1 个路径 helper）；自检该报告已为空，`pnpm check` 46 文件 328 例仍绿 |
| T87 | 治理自检增强：构建残留与文档失效路径 | tooling | 把 T84 的部署事故变成自动拦截 | `scripts/governance/check-project.ps1` 第 13/14 项 | 人为丢一个旧 XML 到 `target/classes` 能报 ERROR；当前文档不存在指向已删文件的路径 | DONE | 第 13 项：`target/classes` 有、`src/main/resources` 无的资源判 ERROR（陈旧 class 判 WARN），已用探针文件验证会命中后复原；第 14 项：README/AGENTS/docs 顶层/architecture/modules/standards 里 `` `路径` `` 是否存在（历史目录豁免），据此修掉 `docs/07` 两处指向已删 `10-TESTING-QUALITY.md`/`12-MULTI-AGENT-WORKFLOW.md` 的引用、`FILE_NAMING.md` 仓库外路径写法；当前 ERROR 0 / WARN 2 |
| T89 | 写作 worker 运行时指标 | writing / ops | 用指标回答「多少批改走 AI、多少降级、失败多少、耗时多少」，不再只靠日志 | `writing/worker/WritingReviewWorker.java`、`WritingReviewWorkerTest.java` | `/actuator/prometheus` 暴露 `writing_review_completed_total{engine}`、`writing_review_processing_seconds{engine}`、`writing_review_failed_total`；单测断言计数 | DONE | worker 注入 `MeterRegistry`（构造器 5 参）：成功落库后按 `outcome.modelId()` 记 completed counter + processing timer，失败先 `failedCounter` 再走重试；测试 4 例补 `SimpleMeterRegistry` 并断言 `completed{engine=rule-based-v1}=1`、`processing.count=1`、`failed=1`；全量 Java **552 例 0 失败**；重建 `ielts-business-api:m0-51` 部署，e2e 12/12，容器内带 token 查 `/actuator/prometheus` 实测 `writing_review_completed_total{engine="rule-based-v1"} 1.0`、`writing_review_processing_seconds_count{engine="rule-based-v1"} 1`、`writing_review_failed_total 0.0` |
| T90 | 治理自检去噪：已知副本降级 | tooling | 让重复文件 WARN 只剩真问题，不再被 Helm 必需副本淹没 | `scripts/governance/check-project.ps1` 第 4 项 | 已知成对副本判 INFO；注入任意同内容副本仍判 WARN | DONE | 第 4 项新增已知成对判定（`helm files/{mysql-init,redis-start-secure}.sh` ↔ `infra/` 源，且组内恰好 2 个），命中记 INFO 并说明漂移由第 5 项守护；探针验证：复制 `FILE_NAMING.md` 为 `FILE_NAMING_copy_probe.md` 后脚本 ERROR 0 / WARN 2（新副本被报「内容完全相同」），探针删除后回到 WARN 1（仅未提交改动）、INFO 5；`AGENTS.md` 新增 §6.2 说明口径 |
| T91 | 写作 e2e 补改写/对比链路 | writing / qa | 让「改写→v2→两版对比」也有可重复的自动化证据，不只靠单测 | `scripts/e2e/writing-review.ps1`、`docs/modules/writing.md` | 脚本 19 项全 PASS；改写得 v2、`root_id` 指向首版、`comparison` 有 current/previous 与 4 维 deltas；产生记录自清理 | DONE | 新增 §5：POST `/reviews/{id}/revise` → 新 `reviewId`、`version=2`、`rootId=首版 id` → 轮询 COMPLETED → `GET /reviews/{id}/comparison` 得到 `current.version=2` / `previous.version=1` / `deltas.criteria=4` / `deltas.wordCount=-34`；实跑 **19/19 PASS**，清理 2 条验证记录（`writing_reviews` 回到 1 条历史）；顺带把「首版 `root_id` 为 NULL」「`comparison.current` 无 `id` 字段」两个口径写进 `writing.md` §2 |
| T92 | 生词本每行可展开完整词条解析 | vocabulary / web | 用户反馈生词本只有「单词 + 音标 + 中文释义」，看不到词性、发音、CEFR、主题标签、例句，等于收藏了还得回词库重查 | `services/java/.../vocabulary/{domain/VocabularyNotebookRow,dto/VocabularyNotebookItemDto,service/VocabularyService}.java`、`mappers/vocabulary/VocabularyMapper.xml`、`contracts/openapi/platform.yaml`、`apps/web/src/{api/types.ts,views/VocabularyNotebookView.vue,tests/VocabularyNotebookView.spec.ts}`、`scripts/e2e/vocabulary-notebook.ps1` | 接口返回 `partOfSpeech/phoneticUk/phoneticUs/audioUkUrl/audioUsUrl/cefr/topic/topicLabel/tags`；展开行渲染双音标+分口音发音+CEFR/主题/标签+释义/搭配/例句，缺字段不造假 | DONE | `VocabularyMapper.xml` 的 `Notebook_Union` 补 8 个词条字段、`selectNotebook` 改 `MAX(t.xxx)` 聚合、resultMap 补 8 个 `<arg>`；`VocabularyService.toNotebookItemDto` 传新字段 + `splitTags` + `VocabularyTopic.labelOf`；Java **552 例 0 失败**（含 `VocabularyServiceTest` 新增 7 条解析字段断言）、web **46 文件 / 335 例**通过、`check:openapi` exit 0；重建 `ielts-business-api:m0-52` + `ielts-web:m0-74` 部署，实测 `GET /api/v1/vocabulary/notebook` 返回 `partOfSpeech:"adj."`、`cefr:"B1"`、`topicLabel:"科技"`、`tags:["technology","writing"]`；新增只读 e2e `vocabulary-notebook.ps1` **9/9 PASS**；回归 smoke 30/30、词书 67/67、写作 19/19 |
| T93 | 写作 AI 开关默认打开 | writing / infra | 让学员直接看到 ai-service 启发式分值，同时保留一键回退与可用性降级 | `application.yml` 加 `app.writing.ai.{enabled,base-url,connect-timeout,read-timeout}`（enabled 默认 true）、`compose.yaml` 默认值 false→true、`WritingProviderConfiguration` 注释、镜像 `m0-55` | 默认部署下 `model_id=ai-service-heuristic-v1`；显式 `APP_WRITING_AI_ENABLED=false` 回到 `rule-based-v1`；停 ai-service 仍能完成且记 `rule-based-v1-fallback` | DONE | 三分支实测：默认 `printenv …=true` → `model_id=ai-service-heuristic-v1`（`writing-review.ps1` 19/19）；`APP_WRITING_AI_ENABLED=false` 重建容器 → `rule-based-v1`（19/19）；`docker stop ai-service` → `rule-based-v1-fallback` + WARN `writing_ai_review_failed_fallback_to_rules`（19/19），随后恢复；Java **538 例 / 0 失败**，镜像 `m0-55` 6 容器 healthy；文档同步 `writing.md`、`PROJECT_STATUS`、`ROADMAP`、`03-ARCHITECTURE`、`09-ASYNC-AI-WORKFLOWS`、`ADR 0009`（第 3 条加修订注记） |
| T94 | 词库补英/美双音标与美音音频 | vocabulary / data | 生词本与背单词只有英音、音标退回旧单字段，学员看不到美音也点不了美式发音 | `tools/vocab-audio/` 三个脚本（`fetch_audio_accent.py` / `fetch_phonetics.py` / `build_audio_sql.py`）+ `data/vocab-audio/us/` + `vocab_words.{phonetic_uk,phonetic_us,audio_us_url}` | 5057 词中三列都有 >99% 实值；`/audio/us/<word>.mp3` 200；生词本/背单词/词库三处都显示英与美 | DONE | `phonetic_uk` 5006、`phonetic_us` 5025、`audio_us_url` 5054（实测 SQL）；美音 5054 个 mp3 / 63 MB；抽查 `abnormal /æbˈnɔːml/ /æbˈnɔːrml/`、`accommodation /əˌkɒməˈdeɪʃn/ /əˌkɑːməˈdeɪʃn/`；e2e 9/9 + 70/70 + 30/30；截图 `t94-library-1440.png`（48 卡全有音标）、`t94-study-1440.png`（英/helθ/ 美/helθ/）；`illustration_url` 当时仍 0，方案见进展 §11（T95 已起 225 词试点） |

| T95 | 词库插图试点（具体名词 261 词） | vocabulary / web | 词库卡片与详情只有首字母占位，学「airport / zoo / ambulance」这类具体名词没有视觉锚点 | `tools/vocab-illustrations/{emoji_map.json,fetch_illustrations.py}`、`apps/web/public/illustrations/**`（SVG + `ATTRIBUTION.md`）、`V40__vocab_illustrations_backfill.sql`、`V41__vocab_illustrations_more_nouns.sql`、`nginx.conf` 新增 `/illustrations/`、`VocabularyLibraryView.vue`（图/首字母兜底 + 页脚署名）、`WordDetailDrawer.vue`（详情配图） | 有图的词在卡片与详情都显示配图且不影响布局；无图的词不塞占位；授权可追溯；迁移可复现 | DONE | 映射表 **465** 词、词库命中 **261** 词（`illustration_url` 非空 261/5057 ≈ 5.2%；`V40` 225 + `V41` 36，后者按 emoji 官方名与词条逐字匹配筛出）；SVG 全部为 Twemoji 15.1.0（CC-BY 4.0，署名在 `apps/web/public/illustrations/ATTRIBUTION.md`、词库页页脚、`docs/modules/vocabulary.md`）；`V40`/`V41` 实测 Flyway `now at version v41`；`GET /illustrations/<码位>.svg` 200 `image/svg+xml` `max-age=604800`（旧按词命名的路径已 404）；**261 词共用 226 个文件**（同义词同图，磁盘无重复，`check-project` 重复文件项回到 0）；Web **46 文件 / 336 例**（新增 1 例：有图画图、无图回溯首字母）；镜像 `ielts-web:m0-77` + `ielts-business-api:m0-57` 6 容器 healthy；截图 `_local/ui-verify/shots/{t95-library-1440,t95-drawer-1440,t95-library-390}.png`；抽象词不配图（配错图比没图更糟），扩量与图源见 `docs/modules/vocabulary.md` |
| T96 | 配图接入背单词卡与生词本 | vocabulary / web + business-api | 225→261 词的配图只出现在词库卡片和详情抽屉，学员真正在背单词、翻生词本时看不到；生词本 item 也没有这层字段 | `VocabularyNotebookRow`/`VocabularyNotebookItemDto` 加 `illustrationUrl`、`VocabularyMapper.xml`（`Notebook_Union` + resultMap + select）、`contracts/openapi/platform.yaml`、`VocabularyView.vue`（词形旁 38px 缩略图，`study-illustration`）、`VocabularyNotebookView.vue`（展开区 22px 缩略图，`notebook-illustration-*`）、`VocabularyMistakeItemDto` + `VocabularyMistakesView.vue`（错词本词前 30px 缩略图，`mistakes-illustration-*`） | 有图的词在单词卡与生词本展开行都出图，无图的抽象词不渲染节点、不占位；契约与 DTO 同步，老客户端不受影响 | DONE | 学习队列本来就带 `illustrationUrl`（`VocabularyStudyItemDto`），只补前端；生词本透传实测：临时收藏 `chair` → `GET /notebook` 返回 `illustrationUrl=/illustrations/1fa91.svg`（抽回后 total 回到 5）；截图 `_local/ui-verify/shots/{t95c-notebook-1440,t95c-notebook-390}.png` 均 1 张配图；错词本 `VocabularyMistakeRow` 早就带 `illustration_url`，只差 DTO 透传；实测 `GET /notebook/mistakes` item 含 `illustrationUrl`（当前 7 条错词都是抽象词，值为空）；Java **519** 例、Web **46 文件 / 339** 例、pytest 25、`redocly lint` exit 0 全绿；镜像 `ielts-web:m0-80` + `ielts-business-api:m0-59`；`check-project` ERROR 0 |
| T98 | 运维端二期（系统与容量 + 审计追溯） | ops / web + business-api | 运维端只有监控/消息流/健康三页：看不到 JVM、存储、DB 容量、Redis、依赖状态；`audit_logs`（1600+ 行）只有写入没有查询，合规追溯只能进 DB 手写 SQL | `ops` 包新增 `OpsSystemController`/`OpsSystemService`/`JdbcOpsSystemRepository`/`HttpAiServiceProbe`；`identity` 包新增 `AuditLogRow`/`AuditLogQuery`/`JdbcAuditLogQueryRepository`；`OpsAuditController`/`OpsAuditQueryService`；`OpsErrorCodes` 加 `OPS_AUDIT_NOT_FOUND`；前端 `OpsSystemView.vue`、`OpsAuditView.vue` + 路由/菜单/常量/API；契约 3 path + 17 schema | 每段探测独立降级不拖垮整页；审计筛选非法值统一 400 `OPS_INVALID_FILTER`、未知 id 404；OPS 之外 403；分页/计数口径与事件页一致 | DONE | Java **546 例 / 0 失败**（business-api 527 = 520 + `OpsSystemServiceTest` 2 + `OpsAuditQueryServiceTest` 5 + `opsRoutes` 等既有，api-gateway 19）；Web **48 文件 / 348 例** + `vue-tsc`/ESLint/Prettier/`vite build` exit 0；`check:openapi` **88 path / 301 schema，0 warning**；`check:python` 25 通过；`check-project` ERROR 0（见交付说明）；容器实测 `m0-61`/`m0-81`：`/ops/system` 依赖 `ai-service UP 4–51ms`、`/ops/audit` counts 1552/103/1655、错误分支 400/404/401/403 与 1440/390 截图均见交付说明；详见 `docs/project-governance/deliveries/2026-12-28-ops-console-v2.md` |
| T100 | 可信代理与客户端 IP 解析（SEC-01） | identity / web / infra | `ClientAddress` 取 `X-Forwarded-For` 最左值、nginx 用 `$proxy_add_x_forwarded_for` 追加，客户端每换一个伪 IP 就是新限流桶，审计 `client_ip` 也可伪造 | 新增 `TrustedProxyProperties` + `TrustedProxyResolver`（CIDR 白名单、从右向左取第一个不可信跳点、IPv4/IPv6 严格字面量解析完全不调用名称服务、启动即校验 CIDR、非本地环境缺可信代理配置直接拒绝启动）；`ClientAddress` 改为委托解析器，限流/审计/运维审计共用同一结果；nginx 改覆盖式 `X-Forwarded-For $remote_addr`；compose（`backend-network` 固定 `172.19.0.0/16`）与 Helm（development 缺省 `10.244.0.0/16`，staging/production 不配置则 `helm template` 直接失败）注入 `APP_TRUSTED_PROXIES` | 对端不可信时忽略全部转发头；可信链取右侧真实跳点；限流与审计结果一致 | DONE | 新增 21 例解析/启动策略单测 + 3 例认证切片测试；Java **570 例 / 0 失败**（business-api 551 + gateway 19）；实机伪造 `X-Forwarded-For` 审计恒记真实客户端 `172.18.0.1`，轮换伪 IP 第 9 次起 429（前序探测已计入一次失败）；详见 `docs/project-governance/deliveries/2026-12-28-trusted-proxy.md` |
| T99 | 学员端 5 条词汇接口补契约 | vocabulary / contracts | `GET /study/review/queue`、`POST /study/answer`、`GET /stats`、`GET|PUT /settings`、`GET /tags` 这五条前后端都在用，契约里却完全没有：没有请求/响应模型，客户端只能照着 TS 类型猜字段，DTO 一改就静默漂移 | 只改 `contracts/openapi/platform.yaml`：新增 5 path / 6 操作 / 13 schema（`VocabularyReviewQueueData`+Envelope、`VocabularyAnswerRequest`/`Data`+Envelope、`VocabularyStateCounts`、`VocabularyTopicStat`、`VocabularyHeatmap`、`VocabularyStatsData`+Envelope、`VocabularyTag`、`VocabularyTagListData`+Envelope）；修正 `VocabularySettingsData.bookId` 可空、`/study/queue` 的 `limit` 上限 500→100 | 契约与实现逐字段一致（可空、范围、枚举、错误码都对得上）；真实响应能通过 schema 校验；不动业务代码 | DONE | 先读 `VocabularyController`/`VocabularyStudyService`/`VocabularyPlanRules`/`VocabularyCatalogService` 与 8 个 DTO，再用学员 `ui.check.1225` 实机打 6 个成功分支 + 9 个错误分支（`VOCABULARY_RATING_INVALID`、`VOCABULARY_STUDY_MODE_INVALID`、`VOCABULARY_WORD_NOT_FOUND`、未知字段→`VALIDATION_ERROR`、`limit=0/abc`→`VALIDATION_ERROR`、`VOCABULARY_PLAN_INVALID`×2、匿名 401）；jsonschema 把真实响应回投契约 **6/6 PASS**（含需求侧 2 个请求体）；`check:openapi` exit 0（**93 path / 314 schema**，0 warning）；`check-project` ERROR 0；详见 `docs/project-governance/deliveries/2026-12-28-vocab-contract.md` |
| T97 | 词库检索排序（完全匹配→词首优先） | vocabulary / web | 搜 `port` 首屏是 `airport`/`export`/`important`，`port` 自己排到第三页；配图试点后首屏全是无图长词，看着像配图没生效 | `services/java/.../mappers/vocabulary/VocabularyMapper.xml` 的 `selectLibraryWords` 排序子句（`CASE` 三级排序，前缀由已有 `pattern` 参数 `SUBSTRING` 得出，不新增方法参数）、`VocabularyMapperXmlBindingTest` 新增 1 例 | 词首匹配排在词中命中前；无关键词仍是字母序；分页与 `totalElements` 不变；不改匹配范围 | DONE | 改前/改后实测：`port`（22 条）airport→**port**、`form`（18 条）conform→**form**、`man`（31 条）dormant→**manacle**；容器内 `m0-60` 接口 `GET /vocabulary/library?keyword=port&page=0&size=6` → `port, portable, portfolio, portion, portray, airport`；新测试渲染动态 SQL 断言 `ORDER BY CASE` 与无关键词回落；Java **539 例 / 0 失败**（business-api 520 + gateway 19）、`Vocabulary*Test` 74 例；截图 `_local/ui-verify/shots/{t97-search-port-1440,t97-search-form-1440,t97-search-port-390}.png`；镜像 `ielts-business-api:m0-60`，6 容器 healthy；详见 `docs/project-governance/deliveries/2026-12-27-t97-library-search-ranking.md` |

## 2. 本轮已交付（治理与词书）

| ID | 任务 | 状态 | 证据 |
|---|---|---|---|
| G01 | 项目真实状态审计（根/分支/提交/技术栈/目录） | DONE | `docs/project-governance/AUDIT-2026-12-26.md` §1 |
| G02 | `ielts-backup` 性质鉴定与对比 | DONE | 同上 §2：两份 mysqldump（pre-V32/pre-V33），24 表，非项目副本 |
| G03 | `.idea` 配置审计 | DONE | 同上 §3：无 run config、无 SDK 绑定，仅有失效路径 `E:/桌面/ielts-platform` |
| G04 | 重复文件与可疑文件扫描（911 个跟踪文件按哈希） | DONE | 同上 §4 |
| G05 | 全量 Markdown 真实性核对与冲突记录 | DONE | 同上 §5 |
| G06 | 建立 SOURCE_OF_TRUTH / FILE_NAMING / DOCUMENTATION_STANDARDS | DONE | `docs/project-governance/SOURCE_OF_TRUTH.md`、`docs/standards/*` |
| G07 | 建立 PROJECT_STATUS / ROADMAP / TASK_REGISTRY | DONE | 本目录三份文件 |
| G08 | 自动化检查脚本（只报不删） | DONE | `scripts/governance/check-project.ps1`（12 项：新增前端未引用组件、后端零引用类；用临时探针 `ZzGovernanceProbe.java` 验证过能真的报出来） |
| T70 | 词书选择业务重做（门禁 + 多选 + 每书计划 + 任务分层） | DONE | V36 + 595 例后端 + 328 例前端 + 43 项验收；`docs/project-governance/deliveries/2026-12-26-vocabulary-book-selection.md` |
| T78 | 词汇 12 张表的说法纠正（实为 11 张） | DONE | `information_schema` 计数 11；`docs/04` 已改 |
| G09 | 全量门禁 `ci:check` 首次一次跑通 | DONE | `corepack pnpm ci:check` exit 0，四段 PASS（web / Java / Python / OpenAPI） |
| G10 | 死代码清理：7 个未使用的前端 api 聚合对象 | DONE | 全仓库 grep 无引用后删除；`pnpm check` 46 文件 328 例仍绿 |
| G11 | 死组件清理：`AdminPaperFormDialog.vue`（348 行） | DONE | 全仓库含 spec/脚本/路由 0 引用；删后 `pnpm check` exit 0 |
| G12 | 仪表盘口径回归测试 | DONE | 新增 `DashboardMapperVocabMetricTest`（2 例）；后端 597 例全绿 |
| G13 | 镜像重建与 tag 同步（T83） | DONE | `m0-46` / `m0-70`；43 项业务验收 + 30 项冒烟在镜像上全 PASS |
| G14 | 淘汰方案文档 | DONE | `docs/adr/0008-retire-legacy-vocab-srs.md` |
| G15 | 死 Java 类清理 | DONE | 全 services/java 文本引用扫描 49 个疑似 → 人工核实 47 个是 Spring 装配/接口实现的假阳性，真死类 2 个（`QuestionSetDifficulty` 枚举、`VocabularyTasksDataDto`）；删除后 `mvnw -o -B test` 597 例仍全绿，api 镜像重建并 healthy |
| T71 | 学员自建词书（全链路） | DONE | `V37` 已 apply（`flyway_schema_history` version=37 success=1）；镜像 `m0-48` / `m0-71`；详见交付说明 |

## 3. 门禁记录（每次交付追加一行，不覆盖）

| 日期 | 内容 | 命令 | 结果 |
|---|---|---|---|
| 2026-12-26 | 词书选择业务 | `mvnw -o -B test` | 595 例 / 0 失败 |
| 2026-12-26 | 词书选择业务 | `pnpm --filter @ielts/web check` | 46 文件 / 328 例，exit 0 |
| 2026-12-26 | 词书选择业务 | `pnpm -w run check:openapi` | exit 0，3 warning |
| 2026-12-26 | 词书选择业务 | `scripts/e2e/vocabulary-books.ps1` | 43/43 PASS |
| 2026-12-26 | 治理轮（T80 + 契约弃用） | `mvnw -o -B test` | 595 例 / 0 失败 |
| 2026-12-26 | 收尾轮（G11–G13） | `mvnw -o -B test` | 597 例 / 0 失败（63 surefire） |
| 2026-12-26 | 收尾轮 | `scripts/e2e/smoke.ps1` | 30/30 PASS（m0-46/m0-70） |
| 2026-12-26 | 收尾轮 | `scripts/e2e/vocabulary-books.ps1` | 43/43 PASS（m0-46/m0-70） |
| 2026-12-26 | 收尾轮（G15 删类后） | `mvnw -o -B test` | 597 例 / 0 失败 |
| 2026-12-26 | 收尾轮（新镜像） | `scripts/e2e/smoke.ps1` | 30/30 PASS |
| 2026-12-26 | 收尾轮 | `pnpm -w run ci:check` | exit 0，四段 PASS |
| 2026-12-26 | 治理轮 | `pnpm --filter @ielts/web check` | 46 文件 / 328 例，exit 0 |
| 2026-12-26 | 治理轮 | `pnpm check:python` | exit 0（ruff / format / mypy 8 文件 / pytest 13） |
| 2026-12-26 | 治理轮 | `pnpm -w run check:openapi` | exit 0，3 warning |
| 2026-12-26 | 治理轮 | `pnpm ci:check` | exit 0，四段 PASS |
| 2026-12-26 | 治理轮 | `docker compose config --quiet` | exit 0 |
| 2026-12-26 | 治理轮 | `scripts/governance/check-project.ps1` | ERROR 0 |
| 2026-12-26 | T71 自建词书 | `pnpm --filter @ielts/web check` | 46 文件 / 333 例，exit 0 |
| 2026-12-26 | T71 自建词书 | `mvnw -o -B test`（services/java 根） | 612 例 / 0 失败（business-api 593 + api-gateway 19） |
| 2026-12-26 | T71 自建词书 | `scripts/e2e/vocabulary-books.ps1` | 67/67 PASS（m0-48/m0-71） |
| 2026-12-26 | T71 自建词书 | `scripts/e2e/smoke.ps1` | 30/30 PASS（m0-48/m0-71） |
| 2026-12-26 | T71 自建词书 | `pnpm -w run check:openapi` | exit 0，3 warning |
| 2026-12-26 | T71 自建词书 | `pnpm check:python` | exit 0（ruff / format / mypy 8 文件 / pytest 13） |
| 2026-12-26 | T84 题库接口收敛 | `mvnw -o -B test`（services/java 根，clean 后） | 543 例 / 0 失败（business-api 524 + api-gateway 19）；较 T71 时的 593 少 22 例，为删除 `AdminPracticeServiceTest`(14) 与 `AdminPracticeQuestionMutationTest`(8)；上表 612 为旧口径，实测以本行为准 |
| 2026-12-26 | T84 题库接口收敛 | `pnpm --filter @ielts/web check` | 46 文件 / 333 例，exit 0 |
| 2026-12-26 | T84 题库接口收敛 | `scripts/e2e/smoke.ps1` | 30/30 PASS（m0-49 / m0-72） |
| 2026-12-26 | T84 题库接口收敛 | `scripts/e2e/vocabulary-books.ps1` | 67/67 PASS（m0-49 / m0-72） |
| 2026-12-26 | T84 题库接口收敛 | `docker compose up -d` + `docker compose ps` | 6 容器 healthy（前一次因 jar 残留已删 `AdminPracticeMapper.xml` 失败，`mvnw clean package` 后重建 `m0-49` 通过） |
| 2026-12-26 | T84 题库接口收敛 | `node scripts/dev/seed-drills.mjs`（重跑） | 幂等生效：`done 0 sets, skipped 4` |
| 2026-12-26 | T85 写作 AI 批改 Step 1 | `mvnw -o -B test`（services/java 根） | **552 例 / 0 失败**（business-api 533 + api-gateway 19）；较 T84 的 543 +9，为 `AiServiceWritingReviewerTest`(5) + `DegradingWritingReviewerTest`(4) |
| 2026-12-26 | T85 写作 AI 批改 Step 1 | `pnpm -w run check:python` | exit 0：ruff 通过 / format 14 文件 / mypy 11 文件 / pytest **25 passed**（golden 回归 6 例 + 长度上限 2 例）（含新增 `tests/test_writing.py` 4 例） |
| 2026-12-26 | T85 写作 AI 批改 Step 1 | `mvnw -o -B -q -DskipTests test-compile` | exit 0（发现 `WritingReviewWorkerTest` 仍 mock 旧 `review` 后同步为 `runReview` + `WritingReviewOutcome`） |
| 2026-12-26 | T88 启用联调 | `docker compose up -d` + `docker compose ps` | 6 容器 healthy（web `m0-72` / business-api `m0-50` / gateway `m0-9` / ai-service `m0-10` / mysql / redis） |
| 2026-12-26 | T88 启用联调 | `scripts\e2e\writing-review.ps1` | 12/12 PASS（新增脚本：提交→轮询→4 维度→同文幂等→`model_id` 与开关一致性；自清理验证记录） |
| 2026-12-26 | T88 启用联调 | 真实提交三分支（同一学员账号，正文每次不同） | 默认 → `model_id=rule-based-v1`；`APP_WRITING_AI_ENABLED=true` → `ai-service-heuristic-v1`；`docker stop` ai-service → `rule-based-v1-fallback` + WARN `writing_ai_review_failed_fallback_to_rules`（`Connect timed out`）；恢复默认后再次提交回到 `rule-based-v1`，4 条验证记录已删 |

| 2026-12-26 | T89 运行时指标 | `scripts\e2e\writing-review.ps1` + 容器内 `curl /actuator/prometheus` | 12/12 PASS；`writing_review_completed_total{engine="rule-based-v1"} 1.0`、`writing_review_processing_seconds_count{engine="rule-based-v1"} 1`（sum 0.04s）、`writing_review_failed_total 0.0`；验证记录按 `reviewId` 自清理 |

| 2026-12-26 | T90 自检去噪 | `check-project.ps1` + 探针副本 | 探针存在时 WARN 2（含真实重复）、删除后 WARN 1（仅未提交改动）/ INFO 5，ERROR 0；证明降级只对已知成对生效 |

| 2026-12-26 | T91 写作 e2e 扩展 | `scripts\e2e\writing-review.ps1`（m0-51） | **19/19 PASS**：改写 v2 + `rootId` 指向首版 + 对比 `current/previous/deltas`；自清理 2 条，DB 回到 1 条历史记录 |

| 2026-12-27 | T92 生词本详细解析 | `mvnw -o -B test`（services/java 根） | **552 例 / 0 失败**；`VocabularyServiceTest` 15 例（新增 8 条解析字段断言：`partOfSpeech=n.`、`phoneticUk=/ˈbenɪfɪt/`、`audioUkUrl`、`cefr=B1`、`topic=HEALTH`、`topicLabel=健康`、`tags=[health,writing]`） |

| 2026-12-27 | T92 生词本详细解析 | `pnpm -w run check:web` + `check:openapi` | web **46 文件 / 335 例**通过、`vue-tsc`+eslint+prettier+vite build 全绿；openapi exit 0（3 条已知 `no-ambiguous-paths` warning） |

| 2026-12-27 | T92 生词本详细解析 | 容器内实测 `GET /api/v1/vocabulary/notebook` | 学员 `ui.check.1225` 5 条收藏均带新字段（如 `efficient`: `partOfSpeech:"adj."`、`cefr:"B1"`、`topicLabel:"科技"`、`tags:["technology","writing"]`、`audioUkUrl:"/audio/uk/efficient.mp3"`）；`phoneticUk/phoneticUs` 这批数据为 `null`（词库只有旧单字段 `phonetic`），前端退回单音标并在无美音时不渲染美音块 |

| 2026-12-27 | T79 旧词汇 SRS 退役 | `mvnw -o -B test`（services/java 根） | **537 例 / 0 失败**（business-api **518** + api-gateway 19）；较 T92 的 552 **-15**，全部是删除的旧路径用例（`VocabularyServiceTest` 9 例 + `VocabularyAuthorizationTest` 6 例），非回归 |

| 2026-12-27 | T79 旧词汇 SRS 退役 | `pnpm -w run check:web` + `check:openapi` + `ci:check` | web **46 文件 / 335 例**通过（阶段筛选用例改写为「断言下拉已不存在」，条数不变）；openapi exit 0（84 条 path）；`ci:check` 四段 PASS（多语种/契约/Java/Python） |

| 2026-12-27 | T79 旧词汇 SRS 退役 | Flyway + 容器内实测 | `V38` 日志 `Migrating ... to version "38 - drop legacy vocab progress"` → `now at version v38`；业务表 25→**24**、`vocab_progress` 存在性 0；学员 token 实测 `/vocabulary/today` 404、`/vocabulary/progress` 404、`POST /vocabulary/{id}/review` 404、`/vocabulary/notebook` 200 且 item 无 `stage` 键 |

| 2026-12-27 | T79 旧词汇 SRS 退役 | `smoke` / `vocabulary-books` / `vocabulary-notebook` / `writing-review` | 30/30、67/67、9/9、19/19 全 PASS（镜像 `m0-53` / `m0-75`，6 容器 healthy）；`check-project.ps1` ERROR 0 / WARN 0 / INFO 5 |

| 2026-12-27 | T93 开关默认打开 | `docker exec … printenv APP_WRITING_AI_ENABLED` + `writing-review.ps1` | 默认 `true` → `model_id=ai-service-heuristic-v1`，**19/19 PASS** |
| 2026-12-27 | T93 开关默认打开 | `APP_WRITING_AI_ENABLED=false` + `docker compose up -d --force-recreate business-api` | 容器内 `printenv=false` → `model_id=rule-based-v1`，**19/19 PASS**（回退开关有效） |
| 2026-12-27 | T93 开关默认打开 | `docker stop ielts-platform-ai-service-1` 后跑 e2e | `model_id=rule-based-v1-fallback`，**19/19 PASS**；日志 WARN `writing_ai_review_failed_fallback_to_rules … I/O error on POST … http://ai-service:8000/v1/writing/review`；随后 `docker start` 恢复 healthy |
| 2026-12-27 | T93 开关默认打开 | `mvnw -o -B test`（services/java 根） | **538 例 / 0 失败**（business-api 519 + api-gateway 19），`clean package` 后镜像 `ielts-business-api:m0-55` 部署 6 容器 healthy |

| 2026-12-27 | T94 双音标与美音 | `python tools\vocab-audio\fetch_audio_accent.py --accent us` | 5057 词抓 5054 个 mp3（63 MB），耗时 247 s；3 个失败全是 `e2etoken*` 残留词 |
| 2026-12-27 | T94 双音标与美音 | `python tools\vocab-audio\fetch_phonetics.py` | 5027/5057 首轮成功 + 4 条重试成功；`phonetic_uk` 5006、`phonetic_us` 5025；26 条为复数/连字符/词组无独立词条 |
| 2026-12-27 | T94 双音标与美音 | 导库后 `SELECT COUNT(*) … SUM(col IS NOT NULL)` | `phonetic_uk 5006 / phonetic_us 5025 / audio_us_url 5054 / audio_uk_url 5054`（总 5057）；`GET /audio/us/ability.mp3` 200 audio/mpeg 17240 B |
| 2026-12-27 | T94 双音标与美音 | `vocabulary-notebook` / `vocabulary-books` / `smoke` | 9/9、70/70、30/30 全 PASS；UI 截图 `_local/ui-verify/shots/{t92-notebook-open-1440,t94-library-1440,t94-study-1440,t94-study-390}.png` |

| 2026-12-27 | T95 插图试点 | `python tools\vocab-illustrations\fetch_illustrations.py --words _local\vocab-words.tsv` | 映射 429 词、词库命中 **225**（其余 204 个词库里没有，属正常）；下载 **225/225 成功**、0 失败（`doctor`/`nurse`/`pilot` 三个 ZWJ emoji 需保留 VS16 文件名） |
| 2026-12-27 | T95 插图试点 | `docker compose up -d --wait` + SQL 核查 | `V40` 应用成功（`now at version v40`）；`SELECT COUNT(*) FROM vocab_words WHERE illustration_url IS NOT NULL` = **225** |
| 2026-12-27 | T95 扩量 | 同上（`V41` 重放） | `V41` success=1（`now at version v41`）；非空 **261** / 不同 URL **226**；`/illustrations/{1fa91,1f695,1f9fd,1f6eb}.svg` 200 `image/svg+xml`；`check-project` ERROR 0 / 重复文件 0；微基准 226 个 SVG 合计 **375 KB** |
| 2026-12-27 | T96 配图接入 | `GET /api/v1/vocabulary/notebook`（临时收藏 `chair` 后） | item 带 `illustrationUrl=/illustrations/1fa91.svg`；`node _local/ui-verify/shot-notebook-illustration.mjs` 1440 / 390 各 1 张配图；取消收藏后 total 6→5，不留残留 |
| 2026-12-27 | T95 插图试点 | `Invoke-WebRequest http://127.0.0.1:5173/illustrations/*.svg` | `/illustrations/1f6eb.svg`（airport）、`/illustrations/1f48a.svg`（medicine/pharmacy/tablet）、`/illustrations/1f30a.svg`（ocean/wave）全 200 `image/svg+xml`；旧 `/illustrations/airport.svg` 404（改为按码位命名后已删除）；`vaccine` 无映射、无文件 |
| 2026-12-27 | T95 插图试点 | `pnpm --filter @ielts/web check` | **46 文件 / 336 例**全通过（新增 `有插图的词在卡片和详情抽屉里都显示配图，没图的词退回首字母`），`vue-tsc` + ESLint + Prettier + `vite build` 全绿 |
| 2026-12-27 | T95 插图试点 | `node _local\ui-verify\shot-illustration.mjs` | 搜 `ani` 页 20 卡里 1 张带图（animal），抽屉 `word-detail-illustration` src=`/illustrations/1f6eb.svg`；1440 与 390 两档布局未破 |

| 2026-12-27 | T95 部署后回归 | `smoke.ps1` / `vocabulary-notebook.ps1` / `writing-review.ps1` | **30/30、9/9、19/19 全 PASS**（镜像 `m0-76`/`m0-56`，6 容器 healthy）；`vocabulary-books.ps1` 未复跑（T95 未改动词汇接口，且脚本会新建 e2e 词书加重已有残留，等清理授权一起做） |
| 2026-12-27 | T97 检索排序 | 容器内 `GET /api/v1/vocabulary/library?keyword=port`（镜像 `m0-60`） | 首 6 词 `port, portable, portfolio, portion, portray, airport`（改前 `airport, export, important, imports, opportunities, opportunity`）；`form` → `form, formal, format, former, formidable, forms`；无关键词仍 `abbreviation, ability, abnormal, abolish, aboriginal` |
| 2026-12-27 | T97 检索排序 | `mvnw -o -B test` + `node _local/ui-verify/shot-search-rank.mjs` | Java **539 例 / 0 失败**（business-api **520** = 519+1 新例 + api-gateway 19），`Vocabulary*Test` 74 例；截图 1440/390 首屏词序与接口一致，390 布局未破；`check-project` ERROR 0 |
## 4. 任务写法约定

- 一行一个任务；ID 用 `T<数字>`（产品/技术）或 `G<数字>`（治理），不复用。
- 「修改范围」写目录或包，不写「全仓库」。
- 「验收条件」必须可用命令或脚本判定。
- 状态变更时同步改「证据」列；证据只能是路径、命令输出或脚本名。
- 已完成任务的详细叙述进 `docs/project-governance/deliveries/`，本表只留一行。
