# 05 — API 契约规范

## 1. 通用约定

- 前缀：`/api/v1`
- JSON 使用 camelCase。
- 请求和响应编码 UTF-8。
- 时间使用 ISO 8601，统一 UTC。
- 分页参数：`page` 从 1 开始，`pageSize` 默认 20，最大值 100。
- 认证：Bearer access token；刷新令牌按安全方案存储与轮换。
- 所有业务接口执行认证、租户解析、权限检查和输入校验。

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

错误信息不得包含 SQL、内部堆栈、密钥或敏感数据。错误码应稳定、可供前端处理。

## 4. 初期接口建议

### Auth
- `POST /api/v1/auth/register`
- `POST /api/v1/auth/login`
- `POST /api/v1/auth/refresh`
- `POST /api/v1/auth/logout`
- `GET /api/v1/me`

### Learning
- `GET /api/v1/learning/dashboard`
- `GET /api/v1/learning/goals`
- `PUT /api/v1/learning/goals`

### Vocabulary
- `GET /api/v1/vocabulary`
- `POST /api/v1/vocabulary/{id}/favorite`
- `DELETE /api/v1/vocabulary/{id}/favorite`
- `GET /api/v1/vocabulary/review-due`
- `POST /api/v1/vocabulary/reviews`

### Practice
- `GET /api/v1/practice/question-sets`
- `GET /api/v1/practice/question-sets/{id}`
- `POST /api/v1/practice/sessions`
- `POST /api/v1/practice/sessions/{id}/submit`
- `GET /api/v1/practice/sessions/{id}/result`

### Writing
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
- 同一用户/租户范围内键值唯一；
- 服务端保存请求摘要与最终结果；
- 同键不同请求体返回冲突；
- 幂等记录保留时间需配置并文档化。

## 7. OpenAPI

所有接口必须维护 OpenAPI 规范。接口实现、DTO、校验和文档必须一致。前端类型可由 OpenAPI 生成，避免手工定义长期漂移。
