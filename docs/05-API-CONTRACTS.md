# 05 — API 契约规范

> 状态：冻结
> 依据：实际代码、Flyway 迁移、`contracts/openapi/platform.yaml`、自动化测试
> 最后核对：2026-12-26

> 冻结基线：M1-1 / T01（2026-12-24）。公开 API 的唯一事实来源是 `contracts/openapi/platform.yaml`；本文说明通用约定与冻结边界。认证令牌策略见 `docs/adr/0003-auth-token-strategy.md`。

## 1. 通用约定

- 前缀：`/api/v1`
- JSON 使用 camelCase。
- 请求和响应编码 UTF-8。
- 时间一律 RFC 3339 UTC 字符串，以 `Z` 结尾，例：`2026-12-24T08:00:00Z`。
- ID 一律 UUID v4 字符串（`format: uuid`）。
- 分页参数：`page` 从 1 开始，`pageSize` 默认 20，最大值 100。
- 认证：Bearer access token（HS256 JWT，900 秒 / 15 分钟；`sub`=userId、`role`=`STUDENT|ADMIN`、`jti`、`iat`、`exp`、`iss`=`ielts-platform`、`aud`=`ielts-web`；**不设 `tid`**，产品无租户）。refresh token 为不透明随机串，30 天有效，放 JSON body 不放 URL，服务端只存 SHA-256 hex，每次刷新轮换并检测复用；密码使用 BCrypt cost 12。
- 契约全局 `security: []`；仅需要鉴权的 operation 声明 `security: [{ bearerAuth: [] }]`。当前受保护接口为 `POST /api/v1/auth/logout` 与 `GET /api/v1/me`。
- **默认拒绝原则**：`security: []` 只表示"该接口不需要用户身份"，不代表"业务 API 默认放行"。网关与业务 API 必须以默认拒绝为基线，任何新增接口必须显式声明鉴权方式并经契约评审，禁止隐式匿名开放。
- **不使用 403/404 的接口**：本切片 `GET /api/v1/me` 不使用 403；错误码与 HTTP 状态的映射以契约 §3.1 为唯一事实源。
- 所有业务接口执行认证、角色校验和输入校验；`/api/v1/health` 与三个公开认证接口（register、login、refresh）按契约匿名放行；其余一律要求认证，`/api/v1/admin/**` 另要求 `ADMIN`。
- 响应头：所有响应带 `X-Request-Id`（与现有 health 一致）；新增认证/个人空间接口另带 `X-Trace-Id` 与 `Cache-Control: no-store`；`429 RATE_LIMITED` 额外带 `Retry-After`（整数秒，≥1）。
- Schema 严格性：请求与响应对象统一 `additionalProperties: false`，不使用 `null` 表达缺省；可选字段省略即表示使用默认值。

## 2. 成功响应

```json
{
  "data": {},
  "meta": {
    "traceId": "trace-id"
  }
}
```

分页示例：
```json
{
  "data": [],
  "meta": {
    "page": 1,
    "pageSize": 20,
    "total": 0,
    "traceId": "trace-id"
  }
}
```

`POST /api/v1/auth/logout` 成功返回 `204 No Content`，无响应 body，仍带 `X-Request-Id`、`X-Trace-Id`、`Cache-Control: no-store`。

## 3. 错误响应

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "The request is invalid.",
    "details": [],
    "traceId": "trace-id"
  }
}
```

错误信息不得包含 SQL、内部堆栈、类名、密钥或令牌。错误码应稳定、可供前端处理；前端按 `error.code` 映射中文提示，不直接展示后端原始 `message`。

### 3.1 固定错误码枚举（M1-1 冻结；仅允许追加框架级错误码，追加须在表内注明引入任务）

| HTTP 状态码 | `error.code` | 触发场景 |
|---|---|---|
| 400 | `VALIDATION_ERROR` | 请求体字段校验失败，`details` 给出字段级原因 |
| 409 | `EMAIL_ALREADY_EXISTS` | 注册邮箱已存在 |
| 401 | `INVALID_CREDENTIALS` | 邮箱不存在或密码错误（**必须同码同文案** `Invalid email or password.`，防止账号枚举） |
| 401 | `UNAUTHORIZED` | Bearer 缺失、格式错误或签名无效 |
| 401 | `TOKEN_EXPIRED` | access token 或 refresh token 已过期 |
| 401 | `TOKEN_REVOKED` | refresh token 已撤销/已轮换，或命中复用检测（整族撤销） |
| 429 | `RATE_LIMITED` | 认证尝试频率超限，响应带 `Retry-After` |
| 500 | `INTERNAL_ERROR` | 未预期服务端异常，响应无堆栈 |
| 503 | `SERVICE_UNAVAILABLE` | 仅属于 M0 的 `/api/v1/health`，保持不变；新接口不得复用 |
| 404 | `NOT_FOUND` | 框架级错误码，M1-1 追加：请求路径不存在 |
| 405 | `METHOD_NOT_ALLOWED` | 框架级错误码，M1-1 追加：HTTP 方法不被该路径支持 |
| 403 | `FORBIDDEN` | 框架级错误码，T04 引入：身份有效但无权限 |

> 追加记录：`NOT_FOUND`、`METHOD_NOT_ALLOWED` 由 T03 引入，属框架级错误码，不参与业务分支判断。

补充约定：

- `POST /api/v1/auth/refresh` 每次都作废旧 refresh token 并签发新 token；同一条链共享 `familyId`；已作废/已轮换的 refresh token 再次出现即判定复用，撤销整个 family 并返回 `TOKEN_REVOKED`。
- `POST /api/v1/auth/logout` **幂等**：重复登出仍返回 `204`，不得返回 `401`。
- `GET /api/v1/me` 不使用 `403`：本接口没有跨资源越权场景。

## 4. 已冻结接口（M1-1 / T01）

契约文件：`contracts/openapi/platform.yaml`。后续 T02–T10 全部照此实现，不再返工。

| 方法 | 路径 | operationId | 成功码 | 错误码（`error.code`） |
|---|---|---|---|---|
| POST | `/api/v1/auth/register` | `registerUser` | 201 | `VALIDATION_ERROR`、`EMAIL_ALREADY_EXISTS`、`RATE_LIMITED`、`INTERNAL_ERROR` |
| POST | `/api/v1/auth/login` | `loginUser` | 200 | `VALIDATION_ERROR`、`INVALID_CREDENTIALS`、`RATE_LIMITED`、`INTERNAL_ERROR` |
| POST | `/api/v1/auth/refresh` | `refreshAuthToken` | 200 | `VALIDATION_ERROR`、`TOKEN_EXPIRED`、`TOKEN_REVOKED`、`RATE_LIMITED`、`INTERNAL_ERROR` |
| POST | `/api/v1/auth/logout` | `logoutUser` | 204 | `VALIDATION_ERROR`、`UNAUTHORIZED`、`INTERNAL_ERROR` |
| GET | `/api/v1/me` | `getCurrentUser` | 200 | `UNAUTHORIZED`、`TOKEN_EXPIRED`、`INTERNAL_ERROR` |

原有 M0 运营接口保持不变：`GET /api/v1/health`（`getBusinessHealth`，200/503，`SERVICE_UNAVAILABLE`）。

### 4.1 注册 `POST /api/v1/auth/register`

- 请求（`RegisterRequest`）：`email` 必填、`format: email`、≤255；`password` 必填、8–20 位，需同时包含大写字母、小写字母、数字和英文符号；`displayName` 必填、1–50；`timezone` 可选、默认 `Asia/Shanghai`（IANA 名）；`locale` 可选、默认 `zh-CN`（`zh-CN` / `en-US`）。
- 事务边界：`users` + `user_profiles`；`users.role` 固定写 `STUDENT`，**请求体不接受 role**。

```json
{
  "email": "learner@example.com",
  "password": "Ielts2026!",
  "displayName": "小明",
  "timezone": "Asia/Shanghai",
  "locale": "zh-CN"
}
```

201 响应：`{ data: { user: {id,email,displayName,status,role,createdAt}, accessToken, accessTokenExpiresIn: 900, refreshToken, refreshTokenExpiresAt }, meta: { traceId } }`。

### 4.2 登录 `POST /api/v1/auth/login`

- 请求（`LoginRequest`）：`email`、`password` 均必填。
- 200 响应：与注册 201 的 `data` 结构一致（含新 accessToken / refreshToken）。

### 4.3 刷新轮换 `POST /api/v1/auth/refresh`

- 请求（`RefreshRequest`）：`refreshToken` 必填。
- 200 响应（`AuthTokens`）：`{ data: { accessToken, accessTokenExpiresIn: 900, refreshToken, refreshTokenExpiresAt }, meta }`。
- 轮换后旧 token 立即失效；命中复用检测则撤销整个 family 并返回 `TOKEN_REVOKED`。

### 4.4 登出 `POST /api/v1/auth/logout`

- 需要 `Authorization: Bearer <accessToken>`；请求（`LogoutRequest`）：`refreshToken` 必填，撤销该 token 所在的 family。
- 成功 204 无 body；提交的 refreshToken 必须属于当前 Bearer 身份，否则返回 `401 UNAUTHORIZED`；重复登出同用户幂等 204。

### 4.5 当前用户 `GET /api/v1/me`

- 需要 `Authorization: Bearer <accessToken>`。
- 200 响应（`MeResponse`）：`{ data: { user:{id,email,displayName,status,role,timezone,locale,createdAt} }, meta }`；`role` 实时查库，不用 JWT 里的旧值兜底。

### 4.6 规划中接口（未冻结，仅供后续迭代参考）

以下清单沿用早期规划，尚未在 OpenAPI 中定义，实现前须另行冻结契约。

#### Learning
- `GET /api/v1/learning/dashboard`
- `GET /api/v1/learning/goals`
- `PUT /api/v1/learning/goals`

#### Vocabulary
- `GET /api/v1/vocabulary`
- `POST /api/v1/vocabulary/{id}/favorite`
- `DELETE /api/v1/vocabulary/{id}/favorite`
- `GET /api/v1/vocabulary/review-due`
- `POST /api/v1/vocabulary/reviews`
- 词汇学习（已实现接口，见 OpenAPI 与 `VocabularyController` / `VocabularyStudyController`）：
  - 学习队列、复习队列、生词本、收藏夹、词书、标签、设置、统计等 `/api/v1/vocabulary/**` 端点
  - 学习题型枚举 `VocabularyStudyMode`：`MEANING_CHOICE`（看义选词）、`LISTEN_CHOICE`（听音辨词）、`CLOZE`（语境填词，例句挖空）、`SPELLING`（拼写）、`FLASHCARD`（单词卡）
  - 每次作答写入答题日志（`vocab_answer_logs`），用于错词本与学习报告统计

#### Vocabulary 词书选择（V36 落地，已实测）

进入词汇模块的第一道门：**没有有效学习词书时不允许开始背单词**。前端守卫与后端校验两层都要有，前端校验不能替代后端校验。

| 方法与路径 | 语义 | 关键约束 |
|---|---|---|
| `GET /api/v1/vocabulary/entry` | 模块入口状态 | 返回 `state`（`NO_BOOK` / `BOOK_EMPTY` / `READY` / `ALL_DONE`）、`selectedBookIds`、`activeBookId`、`activeBookName`、`plan`（`newPerDay/newDone/reviewPerDay/reviewDone/targetRetention/listenEnabled/spellingEnabled/studyScope`）、`available`（`newWords/dueReviews/mistakes/masteredDue`）、`totals`（`totalWords/learned/mastered/dueToday`）。`state` 是"能不能开始学"的唯一判据 |
| `GET /api/v1/vocabulary/books?examType=&keyword=` | 词书目录 | 每本返回名称、简介、`examType`、`level`、`totalWords`、`learned`、`mastered`、`due`、`progress`、`preset`、`selected`、`active` 与本书计划；筛选参数来自真实词库，不是写死的分类 |
| `PUT /api/v1/vocabulary/books` | 覆盖式多选 | 请求 `{bookIds, activeBookId?}`，**提交的集合就是最终选择**，未提交的书即被取消选择（幂等）；`activeBookId` 必须在集合内 |
| `POST /api/v1/vocabulary/books/{bookId}` | 把一本书加入学习并设为默认（请求体可省略） | 已选则保留原计划、不重置进度；词书不存在 → `VOCABULARY_BOOK_NOT_FOUND`(404)；请求体与本书计划同样受 `VocabularyPlanRules` 校验 |
| `PUT /api/v1/vocabulary/books/{bookId}` | 仅把这本书设为统计默认书 | 未加入学习 → `VOCABULARY_BOOK_NOT_ADDED`(409)，不影响其它书 |
| `PUT /api/v1/vocabulary/books/{bookId}/settings` | 本书学习计划（部分更新） | `newPerDay` 5–200、`reviewPerDay` 20–1000、`targetRetention` ∈ {0.8,0.85,0.9,0.95}、`studyScope` ∈ {ALL,UNLEARNED,FAVORITES}；未传字段保持原值；越界返回 `VOCABULARY_PLAN_INVALID`(400) |
| `DELETE /api/v1/vocabulary/books/{bookId}` | 取消这本书 | 只删该书的计划行，**历史学习记录全保留**，重新选回来进度还在 |
| `GET /api/v1/vocabulary/study/queue?limit=&mode=` | 今日任务 | `mode` ∈ {`MIXED`,`NEW`,`REVIEW`}；返回 `source`（本批是新词、到期复习还是混排）、`dueCount`、`newCount`、`dailyNewLimit`、`dailyReviewLimit`、`newDoneToday`、`reviewDoneToday`；**新词与复习是两道独立配额**，复习不挤占新词额度 |

边界语义（后端强制，不是前端文案）：

- 未选词书：`/entry` 返回 `NO_BOOK`；直接调 `/study/queue` 返回 **409 `VOCABULARY_BOOK_REQUIRED`**，绝不出题。
- 空词书：`/entry` 返回 `BOOK_EMPTY`；`/study/queue` 返回 **409 `VOCABULARY_BOOK_EMPTY`**。
- 全部学完且今天没有到期复习：`/entry` 返回 `ALL_DONE`，前端给"学完"状态 + 复习/换书入口，而不是"明天再来"。
- 只有到期复习没有新词：`mode=REVIEW` 可用；只有新词没有复习：`mode=NEW` 可用。
- 多本词书：任务范围 = 所选书的单词并集，统计与配额按并集算。
- 切换词书：旧书计划行保留（除非显式取消），历史学习状态按 `(user_id, word_id)` 唯一存储，不会被新书覆盖。
- `PUT /vocabulary/books` 提交空 `bookIds` 是合法的"全部取消"：返回 `NO_BOOK`，不报 500；取消只是删计划行，历史不动（代价是重选回默认 15/200，若要保持原计划需加软删除列，属未实现项）。

#### Vocabulary 管理端词书与标签（m0-44 落地，已实测）

学员看到的词书、考试分类、标签字典全部来自这里维护的数据，前端不写死分类。

| 方法与路径 | 语义 | 关键约束 |
|---|---|---|
| `GET /api/v1/admin/vocabulary/books` | 词书列表（含词数） | 按 `sortOrder`、`name` 排序；返回 `bookId/slug/name/description/examType/level/source/sortOrder/wordCount/builtIn/createdAt/updatedAt` |
| `POST /api/v1/admin/vocabulary/books` | 新建词书 | `name` 1–80 且全局唯一（重名 409 `ADMIN_VOCAB_BOOK_EXISTS`）；`examType` ∈ {IELTS, TOEFL, GRE, CET4, CET6}，缺省 **IELTS**（非法值 400）；`sortOrder` 省略则追加到末位；`slug` 服务端生成；201 + `Location` |
| `PATCH /api/v1/admin/vocabulary/books/{bookId}` | 部分更新 | 未传字段保持原值；`description/level/source` 空串清空；`examType` 空串**保持原值**；未知书 404 `ADMIN_VOCAB_BOOK_NOT_FOUND` |
| `DELETE /api/v1/admin/vocabulary/books/{bookId}` | 删除词书 | 只删**该书的学习计划行**（`vocab_settings` 主键含 `book_id`，不能置 NULL，只能整行删），`vocab_book_words` 随行 CASCADE，**`vocab_reviews` / `vocab_answer_logs` 历史一律保留**；最后一本不可删（409 `ADMIN_VOCAB_BOOK_LAST`）；返回 `{bookId}`，不再复用单词删除的 `{wordId}` |
| `GET /api/v1/admin/vocabulary/tags` | 标签字典 | 带 `wordCount` 与 `builtIn` |
| `POST /api/v1/admin/vocabulary/tags` | 新建标签 | 1–32 字符，重名 409 `ADMIN_VOCAB_TAG_EXISTS` |
| `PATCH /api/v1/admin/vocabulary/tags/{tagId}` | 改名 | 词关联不动；未知 404 `ADMIN_VOCAB_TAG_NOT_FOUND` |
| `DELETE /api/v1/admin/vocabulary/tags/{tagId}` | 删标签 | 连带删词关联，词本身保留；返回 `{tagId}` |

删书的业务后果要讲清楚：学员对这本书的计划行消失，`/entry` 会回到 `NO_BOOK`（若没有其它书），但已学单词的复习记录仍在——重新建一本包含这些词的词书，或加回别的书，进度能对上。

#### Vocabulary 错词本与学习洞察
  - `GET /api/v1/vocabulary/notebook/mistakes?limit=200`：错词列表（答错且未连续答对 2 次的词，按错次从多到少）；返回 `items`、`total`、`clearedCount`
  - `GET /api/v1/vocabulary/notebook/mistakes/queue?limit=20`：错词重练队列（复用学习卡结构，`isNew=false`）
  - `GET /api/v1/vocabulary/notebook/diagnosis`：薄弱词诊断（活跃错词数、已移出错词数、近 30 天作答与正确率、薄弱话题列表、最易错词）
  - `GET /api/v1/vocabulary/report?period=week|month&offset=0..24`：学习周报 / 月报（新旧单词、答题次数、正确率、学习天数、连续学习天数、每日明细、本期薄弱话题、本期最易错单词，以及与上一期对比）

#### Practice
- `GET /api/v1/practice/question-sets`
- `GET /api/v1/practice/question-sets/{id}`
- `POST /api/v1/practice/sessions`
- `POST /api/v1/practice/sessions/{id}/submit`
- `GET /api/v1/practice/sessions/{id}/result`

#### Writing
- `POST /api/v1/writing/submissions`
- `GET /api/v1/writing/submissions/{id}`
- `POST /api/v1/writing/submissions/{id}/submit`
- `GET /api/v1/ai-tasks/{taskId}`
- `GET /api/v1/writing/reports/{reportId}`

## 5. 异步任务提交示例

请求：
```json
{
  "taskType": "IELTS_WRITING_TASK_2",
  "promptId": "prompt-id",
  "body": "作文正文"
}
```

响应：
```json
{
  "data": {
    "submissionId": "submission-id",
    "taskId": "task-id",
    "status": "PENDING"
  },
  "meta": {
    "traceId": "trace-id"
  }
}
```

客户端查询 `GET /api/v1/ai-tasks/{taskId}` 获取状态。不要让提交接口一直等待模型生成。

## 6. 幂等性

对可能重复提交或产生费用的请求支持 `Idempotency-Key`：
- 同一用户范围内键值唯一；
- 服务端保存请求摘要与最终结果；
- 同键不同请求体返回冲突；
- 幂等记录保留时间需配置并文档化。

`POST /api/v1/auth/logout` 除上述通用机制外，按第 3.1 节约定保持业务幂等（重复登出返回 204）。

## 7. OpenAPI

所有接口必须维护 OpenAPI 规范。接口实现、DTO、校验和文档必须一致。前端类型可由 OpenAPI 生成，避免手工定义长期漂移。

冻结契约校验命令：

```powershell
cd E:\桌面\ielts-platform
corepack pnpm check:openapi
```

## 8. 契约冻结与变更控制

- T01 冻结后，`contracts/openapi/platform.yaml` 中的 5 个认证与个人空间接口、固定错误码枚举、响应信封、令牌声明与字段约束即为 T02–T10 的验收基准。
- 实现阶段不得静默改动字段名、状态码、`error.code` 或令牌有效期；确需变更须由 L1 发起契约变更评审并同步更新本文与对应 ADR。
- 契约变更须通过 `corepack pnpm check:openapi`，并在 T09 契约测试中校验关键响应 JSON Schema。
