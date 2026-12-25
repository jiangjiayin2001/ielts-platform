# 05 — API 契约规范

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
- 错词本与学习洞察（学员本人数据，需 STUDENT 角色）：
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
