# 任务看板

> 唯一状态源。只有 L1（主控）可以修改本文件，子 agent 只读。
> 状态：`TODO` / `IN_PROGRESS` / `REVIEW` / `BLOCKED` / `DONE`
> 任务卡：`docs/backlog/M1-1-auth.md`（仅保留粗粒度清单，细则以契约与派单包为准）

## 当前迭代：M1-1 身份、认证与管理员后台

角色模型：仅两类角色 `STUDENT`（学员）/ `ADMIN`（管理员）。**没有教师端、机构端、租户**。

| ID | 任务 | 车道 | 依赖 | 状态 | 分支 | 备注 |
|---|---|---|---|---|---|---|
| T00 | 环境与基线对齐 | L1 | — | DONE | develop | `ci:check` exit 0；Node 22.23.2 偏差已知（L4） |
| T01 | 契约冻结：认证与个人空间 | A1 | T00 | DONE | develop | PR #14 → `e274132`；5 接口 + 8 错误码 + ADR 0003 |
| T02 | 迁移：身份与角色（去租户） | W1 | T01 | DONE | develop | PR #15 建 10 表 → R6 改写为 4 表（users / user_profiles / refresh_tokens / audit_logs），applied v10 实测通过 |
| T03 | 统一响应与全局异常 | W1 | T02 | DONE | develop | PR #16 → `ce84452`；信封/异常/4xx 不落 500 |
| T04 | 安全基座与 JWT（去租户、双角色） | W1 | T03 | DONE | develop | R5 + R5.1 修订；`SecurityConfig` 精确放行、`ROLE_ADMIN` 保护 `/api/v1/admin/**`、无 role claim 不授权；Java 92 例、全仓 107 例（自测），L1 复核 `mvnw verify` exit 0 |
| T05 | 前端基建（路由/状态/请求层） | W2 | T01, T04 | DONE | develop | PR #18 → `56e8362`；原生 fetch 封装（单飞刷新）、router+pinia、错误码中文映射；web 25 例 |
| T06 | 登录页与注册页 | W2 | T05 | DONE | develop | PR #18；注册/登录/学员首页/管理员首页/403/404；不展示后端 message |
| T07 | 认证接口实现 | W1 | T04 | DONE | develop | PR #18；business 99 例；注册硬编码 STUDENT、轮换+整族撤销+复用检测、登出归属校验、no-store、IP+邮箱限流 |
| T08 | 学员仪表盘 | W2 | T06, T07 | DONE | #19 | 三块卡片，学习指标占位「M2 上线」，无假数据（R8 交付，PR #19 已合 `b2e02fd`） |
| T18 | 练习历史（后端只读 + 前端页面） | W1/W2 | T15 | DONE | 本次 | `GET /api/v1/practice/history`：本人已提交、`submitted_at` 倒序、仅 `limit`（20/50，不做 offset）；XML 显式列 + `LEFT JOIN` + 兜底标题；`limit<1`/非数字走 `VALIDATION_ERROR`；前端 `/app/practice/history` 四态页 + 练习中心入口；`PracticeHistoryServiceTest` 4 例；Java 180 例、Web 58 例全绿；真机 E2E：200（1/2 · 50% · 88s）、`limit=999`→200、`limit=0`→400、匿名 401 |
| T09 | 契约与越权测试 | Q1 | T06, T07 | DONE | 本次 | 练习模块 HTTP 层越权矩阵 `PracticeAuthorizationTest` 5 例：匿名 401 / ADMIN 403 / 跨学员 404（与不存在 session 同文案，不泄露存在性）/ 重复交卷 409 / 未交卷看结果 409；真过滤链 + MockMvc + 内存仓储，不连库；Java 176 例 0 失败 |
| T10 | E2E 冒烟与文档 | D1 | T07, T08 | DONE | 本次 | `scripts/e2e/smoke.ps1`（14 项：入口/登录/列表脱敏/详情/越权 403/停用/幂等/过期守卫 409/同目标 400/CSV 导出/匿名 401）+ `scripts/dev/create-admin.ps1`（注册+提权，幂等）；`docs/07` §6.1 写清演示与冒烟命令 |
| T11 | 管理员后台 API（学员管理） | W1 | T07 | DONE | #19 | 4 接口 + V11；脱敏/审计/分页与导出上限走配置；端到端实测停用即撤全族、刷新 401、登录不泄露（R8 交付，PR #19 已合 `b2e02fd`） |
| T12 | 管理员后台前端（学员管理页） | W2 | T11, T05 | DONE | #19 | 列表（搜索/筛选/排序/分页/URL 同步）+ 详情 + 停用/启用（必填原因）+ 导出；仅 ADMIN 入口（R8 交付，PR #19 已合 `b2e02fd`） |
| T13 | 状态变更并发安全（expectedStatus + 409 幂等） | W1/W2 | T11, T12 | DONE | #20 | D19/ADR 0004：条件 UPDATE、0 行→409 `STUDENT_STATUS_CONFLICT`、同状态幂等不重复审计；前端带 expectedStatus 并处理 409（R9 交付，PR #20 已合 `d1ed4f4`，Java 141 例 / Web 53 例） |
| T14-1 | 持久层换原生 MyBatis：基座 + identity 试点 | W1 | T13 | DONE | #23 | ADR 0006：starter 4.1.0 一次装配成功（未走手写 `SqlSessionFactoryBean` 兜底）；`mappers/identity/UserMapper.xml`、`UuidTypeHandler`、`MyBatisIdentityUserRepository` 替换 Jdbc 实现；条件 UPDATE 旧状态进 WHERE 并返回行数；Java 156 例 / Web 53 例 / `ci:check` 全绿 |
| T14-2 | 持久层换原生 MyBatis：admin 模块 | W1 | T14-1 | DONE | #24 | `AdminStudentMapper` + `AdminStudentMapper.xml`（列表/计数/详情/两个条件 UPDATE）+ `StudentStatusTypeHandler` + `MyBatisAdminStudentRepository`，删除 `JdbcAdminStudentRepository`；`AdminStudentMapperXmlBindingTest` 8 例覆盖语句注册、resultMap 构造顺序、XML 红线、绑定与 ORDER BY 白名单；Java 164 例 0 失败 |
| T14-3 | 持久层收口：清理与文档 | W1/D1 | T14-2 | DONE | 本次 | `UuidTypeHandler` 从 `identity.mapper` 归位到 `business.persistence`（两处 XML 引用同步）；`JdbcTemplate` 只剩 `refresh_tokens`、`audit_logs` 与健康探针（ADR 0007 D7.3-b 已登记）；索引按 `EXPLAIN` 复核**无重复无需增删**，结论写进 `docs/04` §5；README 门禁数与持久层说明同步。Java 164 例 0 失败 |

| T15 | 练习切片：题库 + 作答 + 判分（后端） | W1 | T14-3 | DONE | 本次 | V12 四表（CHECK 约束/`DATETIME(3)`/`UNIQUE(session_id,question_id)`）；`practice` 包（domain·mapper+XML·repository·service·dto·api）；5 接口：题库列表/开练/交卷/看结果/重看；交卷为 `IN_PROGRESS→SUBMITTED` 条件 UPDATE，重复交卷 409；`user_id` 只来自 JWT，他人 session 404，ADMIN 403；`PracticeServiceTest` 7 例；Java 171 例 0 失败 |
| T16 | 练习前端：练习中心页 + 个人空间入口 | W2 | T15 | DONE | 本次 | `/app/practice` 三态页（选题→答题→结果+解析），选项按 A/B/C 规范化回传，未答满禁止交卷；`api/practice.ts`、`constants/practice.ts`、5 个 `PRACTICE_*` 错误码中文映射；Web 12 文件 / 53 例通过 |
| T17 | 练习 E2E 实测与演示数据 | D1 | T15, T16 | DONE | 本次 | `scripts/dev/seed-practice.sql`（2 套题 5 题，幂等，非迁移）；实测：登录 200 → 题库 200（中文标题）→ 开练 201 → 交卷 200（1/2，逐题对错与正确答案一致）→ 重复交卷 409 → 结果回读 200；匿名 401、ADMIN 403 |
| T19 | 管理员题库管理（后端首批 + 契约） | W1 | T14-3 | DONE | 本次 | `/api/v1/admin/practice` 4 个操作（列表/新建/详情/追加题目）；level 必填 A1–C2、无哨兵值；`QuestionPayloadValidator` 入库前校验 JSON 结构；追加题目锁父行分配 seq、唯一键冲突 409；审计动作 `ADMIN_QUESTION_SET_CREATE`/`ADMIN_QUESTION_CREATE`；契约补 AdminPractice tag + 3 路径 + 10 schema；Java **219** 例 0 失败 |
| T20 | 对外首页与全站文案去技术术语 | W2 | T06 | DONE | 本次 | `LandingView` 滚动叙事首页（纯 CSS/SVG、`IntersectionObserver` 淡入、进度条、`prefers-reduced-motion` 降级）；根路径改为首页；密码提示改「8–72 个字符（中文算 3 个）」；注册页时区/语言改中文下拉；账号页与后台详情的时区/语言按中文展示；未知错误不再展示 traceId；契约 `scorePercent` 非法 `nullable` 修正；Web 14 文件 / **64 例**通过 |
| T21 | 管理员题库前端页（列表/新建/详情/追加题目） | W2 | T19 | DONE | 本次 | 列表（防抖搜索、条数、空态、失败重试）+ 新建对话框 + 详情页追加题目（单选动态 A–F、判断三选一、简答、解析、409 自动刷新）；管理员入口卡；Web **16 文件 / 77 例**通过；顺带修真实判分 bug：判断题/标签式单选题按选项标签作答永远判错，改为标签↔原文容忍匹配（Java **223** 例 0 失败），冒烟 30 项全 PASS |
| T22 | 练习链路性能：索引 + 排序 + 只读事务 | W1 | T18 | DONE | 本次 | V13 建 `practice_sessions(user_id, status, submitted_at, id)` 复合索引，历史查询走索引、免临时表；`selectSubmittedHistory` 去掉 `CASE WHEN` 改 `submitted_at DESC, id DESC` 消除 filesort；`AdminPracticeService.getQuestionSet` 补 `@Transactional(readOnly = true)`；Java **226** 例 0 失败 |
| T23 | 练习链路性能：题库短缓存 + 交卷复用判分行 | W1 | T22 | DONE | 本次 | `practice/cache/QuestionSetCache`（Redis、TTL 60s、读写与失效全部吞异常降级、空列表也缓存防穿透）；学员列题库命中不查库，管理员建题/加题后主动失效；`buildResult` 增 `answersOverride` 重载，交卷复用刚判分的行、少一次 `findAnswers` 回查；Java **232** 例 0 失败 |
| T24 | 接口文档页（Swagger UI）与前端静态资源优化 | W2 | T21 | DONE | 本次 | `/docs` 页懒加载 `swagger-ui-dist`（独立 1.8MB chunk），契约唯一来源 `contracts/openapi/platform.yaml`（开发态 Vite 中间件直出，镜像内由 nginx 直出 `no-store`）；管理员入口卡「接口文档」；nginx 开 gzip 且 `/assets/` 保持一年 immutable；实测渲染 **20 个 operation**；Web **17 文件 / 79 例**通过 |
| FIX-1 | 登录 403「Invalid CORS request」与管理员显示名乱码 | W1 | T07 | DONE | 本次 | 开发态 CORS 只放白名单 `localhost:5173`，用 `127.0.0.1:5173` 打开时登录被 403 拦下、前端显示成「当前账号不能访问这里」→ 改为同时放行 `localhost` 与 `127.0.0.1`；`user_profiles.display_name` 早期经 GBK 传参写成 `?????`，改为「平台管理员」并同步脚本默认值 |

## 下一迭代（排期待定）

- M1-2 学员资料与账号治理：资料编辑、禁用/启用、审计查询页。
- M2-1 词汇：词表、收藏、生词本、间隔复习。
- M2-2 听力：音频题、听力判分、错题本（阅读练习已在 M1-2 落地）。

## 技术债与前置条件

| ID | 内容 | 优先级 | 归属 |
|---|---|---|---|
| L1 | 缺「非法 APP_ENV 启动即失败」的集成测试 | P2 | M1 配置治理 |
| L2 | 两份环境校验器未抽公共模块 | P3 | 后续重构 |
| L3 | 校验规则需单一事实源 | P2 | M1 配置治理 |
| L4 | 本机 Node 22.23.2 未升 24.19.0（门禁已绿，engine 仅告警） | P3 | 待用户确认 |
| L5 | ~~T04 放行清单与 logout 冲突~~ **已关闭** | — | 定案精确放行（D11） |
| L6 | ~~限流维度未定~~ **已关闭**：IP+邮箱双维度令牌桶（T07 落地） | — | 已定 |
| L7 | `compose.yaml` 固定镜像 tag `m0-8`，改迁移不重建镜像则新迁移不生效（docs/07 §5.1） | P1 | 每次改迁移必做 |
| L8 | 重建镜像的构建上下文是 `services/java`，易错（docs/07 §5.1） | P2 | 已固化 |
| L9 | 12 个 Dependabot 分支未评估 | P3 | 维护窗口 |
| L10 | Actions 免费并发 5，PR 的 CI 结论常未回读 | P2 | 合并前必查 |
| L11 | 练习历史缺 `(user_id, status, submitted_at)` 索引 | P3 | 已关闭：T22 由 V13 补复合索引并去掉 `CASE WHEN` 排序 |
| L12 | `@PreAuthorize` 抛出的 `AccessDeniedException` 无 `@RestControllerAdvice` 映射 | P2 | 过滤链若放松会兜底 500 |
| L13 | 管理端 `getQuestionSet` 两条查询不在同一事务 | P3 | 已关闭：T22 补 `@Transactional(readOnly = true)` |
| L14 | 冒烟脚本每次留下 `e2e+` 学员与「E2E 冒烟题库」，无删除接口只能 SQL 清理 | P3 | 演示库可容忍，生产前补治理脚本 |
| L15 | 非业务 403（如跨域被拒）也走「当前账号不能访问这里」文案，对零 IT 用户有误导 | P3 | 待产品确认文案与引导按钮 |

## 变更记录

| 日期 | 变更 | 操作人 |
|---|---|---|
| 2026-12-24 | 初始化看板与 M1-1 任务卡 | L1 |
| 2026-12-24 | T00 收口：`ci:check` 基线 62.1s（exit 0）；遗留 L4 | L1 |
| 2026-12-24 | T01 完成：PR #14 → `e274132`；HS256 定案、ADR 0003；新增 L5/L6 | L1 |
| 2026-12-24 | 文档整理：新增 `docs/README.md` 导航，ADR 模板迁入（`ae26a65`） | L1 |
| 2026-12-24 | T02 完成：PR #15 → `3d17b24`；暴露 L7/L8 | L1 |
| 2026-12-24 | T03 完成：PR #16 → `ce84452`；新增 `collab/` 协作落盘区 | L1 |
| 2026-12-24 | **范围变更（D12–D14）**：取消教师端/机构端/租户，角色收敛为 STUDENT/ADMIN；V10 改写为 4 表并重建库；新增 T11/T12；删除 M1-3 多租户迭代 | L1 |
| 2026-12-24 | T04 完成：R5 交付 + R5.1 去租户修订；`mvnw verify` exit 0，L1 复核通过 | L1 |
| 2026-12-24 | T05/T06/T07 完成：PR #18 → 56e8362；mvnw verify 99 例 + web check 25 例 + ci:check 全绿；L6 关闭 | L1 |
| 2026-12-24 | R8 派单：W1 做 T11（管理员学员管理 API）、W2 做 T12（管理员前端）+ T08（学员仪表盘空状态） | L1 |
| 2026-12-24 | R8 交付：T11（4 接口 + V11）+ T12（管理页）+ T08（仪表盘占位）；顺手修 db-migrate 缺 PasswordEncoder 导致迁移后进程非 0 退出的真 bug；停用原因落 `audit_logs.note` | L1 |
| 2026-12-24 | R8 合并：PR #19（T08/T11/T12）squash → `b2e02fd`；新增 T13（并发安全）；定案 ADR 0004/0005，D19/D20 | L1 |
| 2026-12-24 | R9 合并：PR #20（T13）squash → `d1ed4f4`；L1 独立复跑 Java 141 例、Web 12 文件 53 例、`ci:check` 0 | L1 |
| 2026-12-24 | PR #21：根 README 重写；删除 `CODEX.md`、`prompts/`、构建垃圾；修正 docs 中的租户/教师残留措辞 → `702af4d` | L1 |
| 2026-12-24 | **持久层改判（D21 / ADR 0006）**：改用原生 MyBatis（不引入 MyBatis-Plus），版本实测 `mybatis 3.5.19` + `mybatis-spring(-boot-starter) 4.1.0`；新增 T14-1/2/3 | L1 |
| 2026-12-24 | T14-1/2/3 合并：PR #23/#24 及持久层收口 → `4ff8fee`（含 PR #28）；identity/admin 全走 MyBatis XML，`JdbcTemplate` 只余 refresh/audit/健康探针；Java 164 例 0 失败 | L1 |
| 2026-12-24 | T15–T17 完成（分支 `feat/m1-2-practice-backend`）：V12 练习四表 + 5 接口 + 练习页 + 种子数据；Java **171** 例 0 失败、Web 12 文件 53 例通过；E2E 全链路实测通过（含重复交卷 409、ADMIN 403） | L1 |
| 2026-12-25 | T19 管理员题库后端首批 + 契约：level 必填、JSON 结构校验、锁父行分 seq；Java 219 例 0 失败 | L1 |
| 2026-12-25 | T20 对外首页与文案去术语：滚动叙事 LandingView、密码/时区提示改人话、未知错误不抛 traceId；Web 14 文件 64 例通过 | L1 |
| 2026-12-25 | T21 管理员题库前端页落地，并修判分容忍匹配（判断题/标签式单选不再永远判错）；Java 223 例、Web 16 文件 77 例、冒烟 30 项全 PASS | L1 |
| 2026-12-25 | 文档收口：删 `milestones/README.md`（计划快照与现状矛盾）、collab 02/04 并入 05 附录；`docs/04` 冻结口径更新为 V1–V12 | L1 |
| 2026-12-25 | T22 性能：V13 复合索引 + 历史查询去 filesort + 只读事务，关闭 L11/L13；Java 226 例 0 失败 | L1 |
| 2026-12-25 | T24 接口文档页：`/docs` 懒加载 Swagger UI、契约由 Vite/nginx 直出、nginx 开 gzip；实测 20 个 operation，Web 17 文件 79 例 | L1 |
| 2026-12-25 | T23 性能：题库 Redis 短缓存（60s、降级静默）+ 交卷复用判分行；Java **232** 例 0 失败 | L1 |
| 2026-12-25 | FIX-1：登录 403（开发态 CORS 未放 `127.0.0.1`）+ 管理员显示名乱码；修后 `127.0.0.1:5173` 登录直达 `/admin`，冒烟 30 项全 PASS | L1 |
| 2026-12-25 | T25 修 5 处 UI 缺陷：成绩页不再露 A/B/C 标签、账号时区、单选正确答案提示、选项选中态、详情非法 id 文案；Web 18 文件 91 例 | L1 |
| 2026-12-25 | T26 全站菜单栏（AppShell）+ 做题页改雅思机考版（状态栏/答题卡/固定操作条）；Web 94 例 | L1 |
| 2026-12-25 | T27 六项走查修复：角色不符整页 403、计时改正向、判断题贴机考、学员首页去死入口、结果页恒显正确答案、列表补「难度」 | L1 |
| 2026-12-25 | 新增 `scripts/dev/clean-e2e-data.ps1`（清理 e2e+ 账号与「E2E 冒烟题库」，支持 -DryRun），演示库已清 | L1 |
| 2026-12-25 | T28 四技能兼容：V14 放开五题型 + `audio_url`、写作/口语不判分口径（`gradable`/`scorePercent` 可空）、前端按题型渲染（听力音频/阅读长文/写作字数/口语 Part+要点+计时）、自制四套样题与听力音频；Java 242 例、Web 99 例 | L1 |
| 2026-12-25 | T28 真机集成走查（豆包）修 5 处：听力音频 MIME 补 `audio/wav` + 长缓存、种子阅读题干换行改用 `CHAR(10 USING utf8mb4)`（原写法被 MySQL 转成 base64）、历史与结果页不可判分题改「待评分」而非 0%、学员首页去掉「功能正在准备中」并给可用入口、历史百分比分母改为可判分题；Java **243** 例、Web **100** 例 | L1 |
| 2026-12-25 | T29 收尾批次（CodeBuddy 写 / 豆包审 + 集成验证）：管理端学员详情新增「练习记录」（`GET /api/v1/admin/students/{id}/practice-history`，复用学员历史 SQL 与 DTO，限 20 条、ADMIN 双闸、落审计），`PracticeHistoryItem` 增 `skill`；落地页文案覆盖听说读写；`/docs` 页排版（补 `--space-*` 变量，此前引用但未定义）；Vite 加最小 `manualChunks`（vendor 与 swagger 分包）；Java **249** 例、Web **18 文件 102 例**、契约通过、冒烟 30 项 | L1 |
| 2026-12-25 | T38–T40 学员侧能力：学习目标 + 仪表盘（V17）、写作批改规则引擎（V21）、词汇收藏与生词本（V22）；CodeBuddy 写 / 豆包审 + 门禁 | L1 |
| 2026-12-25 | T42–T44 题型精练：`/app/drills` 列表按技能/题型/场景筛选，精练答题页改机考观感，题库与整卷题库共用 `question_sets` | L1 |
| 2026-12-25 | T45 管理端题库统一：V23 `question_sets.source_label`，题库列表/新建/改属性/删除/上下架，试卷内的 Part 删除返回 409「这是试卷里的一个部分，请到试卷里删除」 | L1 |
| 2026-12-25 | 走查修 6 处：详解页题干露出 `{{n}}`、写作/口语详解显示「得分 0/0」、真题模拟「上次成绩」假成绩、表格重复「继续作答」按钮、「提交本题」误触发整卷交卷、机考页仍套站内 header（改 `meta.immersive`） | L1 |
| 2026-12-25 | 走查修 2 处（写作报告）：同句重复出现在两条「改写示例」、`per cent` 被拆成高频实词；改写策略改为词级升级 / `%` 缩写 / 补衔接词，改不出差别就不硬造对照 | L1 |
| 2026-12-25 | T46 精练机考化 + 9 题型录入：精练答题页深色 header/题号条/随时交卷/详解页，题型中文标签，管理端可录入多选·匹配·填空·是非未给出；`formatPromptBlanks` 抽公共 | L1 |
| 2026-12-25 | T47 精练划词高亮 + 笔记（`ashore:drill:{sessionId}`）、首页四科统计新增 `submittedSessions`（写作/口语改显示「已提交 N 套」）、管理端 Part 行不再显示整卷时长 | L1 |
| 2026-12-25 | T48 管理端单题编辑/删除：`PATCH`/`DELETE /api/v1/admin/practice/question-sets/{id}/questions/{qid}`，删除后 seq 连续重排，只剩一题返回 409 | L1 |
| 2026-12-25 | 管理端四张表加 `min-width: 0`，801px 下页面级横向滚动消失、只留表格内部滚动；题库列表副标题改为「试卷 · Part N」 | L1 |
| 2026-12-25 | T49 单题删除保护：题目已被学员作答过时返回 409 `ADMIN_PRACTICE_QUESTION_IN_USE`，精练列表「进行中」文案 | L1 |
| 2026-12-25 | 走查修 3 处：首页「最近记录」把精练会话错链到整卷结果页（改按 `paperId`/`questionSetId` 分流并标「题型精练」）、Band 预估只用整卷满 40 题记录、精练列表题组按 Part 1→4 排序且独立题组置底 | L1 |
| 2026-12-25 | 走查修 2 处（精练答题）：判断题/是非题没有 options 时只给一个输入框（改为 TRUE/FALSE/NOT GIVEN 三键并回传原值）、多选题只能单选（改为可多选，回传逗号标签；后端 `PracticeGrader` 既已支持）；Java **420** 例、Web **30 文件 187 例** | L1 |
| 2026-12-25 | 清掉仓库里 `platform\business `（尾随空格）的重复目录，`git status` 不再告警 | L1 |
| 2026-12-26 | 项目治理审查（`项目治理审查报告-2026-12-26.md`）：门禁实测、目录治理、版本漂移、35 份 Markdown 逐份核对；B 档执行——`git rm` 6 个死文件（2 组件 + 2 视图 + 2 spec）、删 4 个 `.log` 与 `services/java/{tmp,.idea}`、根 `.idea` 与仓库 `.codebuddy`（34 份任务卡）移入 `_archive-2026-12-26/` | MainAgent |
| 2026-12-26 | T70 词书选择业务重做（V36）：`vocab_books` 加 `examType/ownerUserId`、`vocab_settings` 加 `review_per_day/listen_enabled/spelling_enabled/study_scope/selected_at`；`/vocabulary/entry` 四态门禁（NO_BOOK/BOOK_EMPTY/READY/ALL_DONE）、`PUT /vocabulary/books` 覆盖式多选、每书计划、`/study/queue?mode=` 新词/复习两道独立配额；删掉「回落 sort_order 最小词书」的默认书逻辑 | MainAgent |
| 2026-12-26 | 修 3 个真实缺陷：① 选了空词书时队列静默返回空（新增 `requireStudyableBooks` → 409 `VOCABULARY_BOOK_EMPTY`）；② `mode=REVIEW` 无到期词时 `source` 谎报 `NEW`；③ 管理端删书 500（`UPDATE vocab_settings SET book_id = NULL` 撞主键 NOT NULL → 改为整行删计划、历史保留）；另修 `selectBookStats` 可见性（管理员建的书 `built_in=0` 学员端看不到） | MainAgent |
| 2026-12-26 | 管理端词书/标签进契约（8 个端点），建书支持 `examType`（IELTS/TOEFL/GRE/CET4/CET6，缺省 IELTS）；删书/删标签返回 `{bookId}`/`{tagId}` 而非复用 `{wordId}`；`check:openapi` exit 0（3 条历史路径歧义警告） | MainAgent |
| 2026-12-26 | 验收：`scripts/e2e/vocabulary-books.ps1` **43 项断言全 PASS**（边界 A–H + 用户隔离 + 计划保存 + 考试筛选 + 删书清理）；Java **595** 例 0 失败、Web **46 文件 328 例**、`pnpm check` exit 0；镜像 `ielts-business-api:m0-44` | MainAgent |
| 2026-12-26 | UI 走查词书选择页（1440/1366/390）：sticky footer 压住最后一行卡片、搜索按钮撑满半屏、7 组小字挤成一坨、进度条 2px 看不清 → 全部修（页面底部留白、按钮收缩、信息分两层、进度条加深加粗、操作区上边框吸底、手机 CTA 全宽）；学习页入口守卫实测：未选书访问 `/app/vocabulary` 会 `replace` 到 `/app/vocabulary/books?reason=no-book` | MainAgent |
| 2026-12-26 | 修「学习进度隔离」残留：`/vocabulary/stats` 的按状态/按话题分布原为全库口径（`countReviewsByState`/`countTopicStats` 只按 user 过滤），现按已选词书过滤，掌握阈值改为传 `VocabularyMastery.STABILITY_DAYS`；镜像升 `m0-45`、web 升 `m0-69` | MainAgent |
| 2026-12-26 | 题库接口收敛（B 档）：删前端未用导出 `listQuestionSets`/`createQuestionSet`/`adminPracticeApi`/`adminQuestionSetsApi`、删 `createAdminQuestionSet`（硬编码旧前缀），旧前缀常量改名 `LEGACY_QUESTION_SETS_PATH` 并写明只读兼容；契约给 5 个旧 operation 标 `deprecated: true`；`check:openapi` 仍 exit 0 | MainAgent |
| 2026-12-26 | 复验：Java **595** 例 0 失败（62 个测试类）、Web **46 文件 328 例** + build、`pnpm check` exit 0、词书验收 **43 项全 PASS**（m0-45 镜像） | MainAgent |
| 2026-12-26 | 治理收尾（B 档后续）：重建 `ielts-business-api:m0-46`、`ielts-web:m0-70` 并同步 compose / Helm values / `kind/load-images.ps1` / `docs/07` 四处 tag；删死组件 `AdminPaperFormDialog.vue`（全仓 0 引用）；新增 `DashboardMapperVocabMetricTest` 钉住「今日背词数读 `vocab_reviews`」 | MainAgent |
| 2026-12-26 | 复验（新镜像）：Java **597** 例 0 失败（63 个测试类）、Web **46 文件 328 例** + build、冒烟 `smoke.ps1` **30 项全 PASS**、词书验收 **43 项全 PASS**；学员实调 `GET /api/v1/dashboard` 得 `today.vocabReviewed=12`（旧口径恒 0） | MainAgent |
| 2026-12-26 | 出退役方案 `docs/adr/0008-retire-legacy-vocab-srs.md`：步骤 1（已做，标 deprecated + 前端无入口 + 仪表盘改表）、步骤 2 删契约/服务/语句、步骤 3 `V37` 删 `vocab_progress`，三步都必须先有 dump；T79 置 BLOCKED 等确认 | MainAgent |
| 2026-12-26 | T71 学员自建词书（后端）：`V37` 加唯一键 `uk_vocab_books_owner_name(owner_user_id,name)`；`VocabularyCustomBookService` 6 方法 + 6 端点（`/vocabulary/custom-books*`）+ mapper 15 语句 + 4 错误码；`VocabularyCatalogItemDto.editable`；`VocabularyCustomBookServiceTest` 11 例、`VocabularyAuthorizationTest` +1 例 | MainAgent |
| 2026-12-26 | T71 前端：词书页「新建我的词书」+ 卡片改名/加词/删除 + 抽屉词表 + 两个弹窗 + 加词 picker；`api/{types,vocabulary}.ts` 6 个调用；`errorCodes.ts` 两处补 4 码；`VocabularyBooksView.spec.ts` +5 例（19 例全绿） | MainAgent |
| 2026-12-26 | T71 真 bug 与守卫：e2e 打真库时 `GET /custom-books/{id}/words` 500（`resultType` 自动映射把 `CHAR(36)` 取成 String，构造器要 UUID → `argument type mismatch`）→ 改显式 constructor `resultMap` + `UuidTypeHandler`；新增 `VocabularyMapperXmlBindingTest` 3 例钉住（改回 `resultType` 即红） | MainAgent |
| 2026-12-26 | T71 验收：`V37` 已 apply（成功 1）；镜像 `ielts-business-api:m0-48`、`ielts-web:m0-71` 并同步四处 tag；Java **612** 例（593+19）0 失败、Web **46 文件 333 例**、`check:openapi` exit 0、`check:python` exit 0、词书 e2e **67/67 PASS**、冒烟 30/30 PASS、6 容器 healthy | MainAgent |
| 2026-12-26 | 死 Java 类清理：扫 `services/java` 全部 java/xml/yaml 文本引用得 49 个疑似，逐个核实后 47 个为 Spring 装配/接口实现假阳性，真死类 2 个（`QuestionSetDifficulty`、`VocabularyTasksDataDto`）→ 删除；`mvnw -o -B test` 597 例仍全绿，api 镜像用新 jar 重建、healthy，冒烟 30 项复跑全 PASS | MainAgent |
