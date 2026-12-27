# 09 — 异步 AI 工作流与 Agent 设计

> 状态：现状 + 规划（§1.1 已实现并测过；§1.2 及其后各节仍为规划）
> 依据：实际代码、Flyway 迁移、`contracts/openapi/platform.yaml`、自动化测试
> 最后核对：2026-12-26（T85 Step 1 落地）

## 1. 写作批改链路

### 1.1 现状（T85 Step 1，已实现）

```text
Client
  -> POST /api/v1/writing/reviews            (business-api)
      -> 同库事务: 写 writing_reviews(PENDING)  (V21)
  -> WritingReviewWorker (@Scheduled 2s, claim 抢占, MAX_ATTEMPTS=3, 退避 30s*attempt)
      -> WritingReviewProvider.runReview(...)
          -> DegradingWritingReviewer (@Primary)
              -> AiServiceWritingReviewer  (POST http://ai-service:8000/v1/writing/review)
              -> 失败/超时/非 2xx -> RuleBasedWritingReviewer 兜底
      -> 写回 report_json + model_id + rubric_version, 状态置 COMPLETED
  -> Client 轮询 GET /api/v1/writing/reviews/{id} 取 report
```

事实约束（都可在代码里核）：
- **没有 MQ**：`compose.yaml` 无 RocketMQ，链路是「HTTP 调用 + worker 既有重试」，不是 Outbox。
- **AI 侧是确定性启发式，不是模型**：`services/ai-service/src/ai_service/writing/analyzer.py` 按词数/段落/衔接词/TTR/常见错误表打分，`LIMITATIONS_NOTE` 明确「非官方分数」，与 Java 规则引擎是**两套独立实现**，分数可能不同。
- **默认打开（T93）**：`app.writing.ai.enabled` 默认 `true`，注册 `AiServiceWritingReviewer`，`model_id=ai-service-heuristic-v1`；显式设 `APP_WRITING_AI_ENABLED=false` 才回到纯规则引擎（`rule-based-v1`），AI 不可用时降级记 `rule-based-v1-fallback`。
- **降级可追溯**：AI 失败时记 `model_id=rule-based-v1-fallback`，不谎称来自 AI。
- 已测：`AiServiceWritingReviewerTest` 5 例（HTTP 桩映射/500/空 criteria/超时/modelId）、`DegradingWritingReviewerTest` 4 例、ai-service `tests/test_writing.py` 4 例。

### 1.2 目标形态（规划，未实现）

```text
Client
  -> Writing API
      -> DB transaction:
           save submission
           create AI task (PENDING)
           create outbox event
  -> Outbox Publisher
  -> RocketMQ
  -> Python AI Worker
      -> claim task / idempotency check
      -> call AI Provider
      -> validate structured result
      -> call Java internal result callback
  -> Java Business API
      -> persist report
      -> mark task COMPLETED
  -> notification
Client polls task status and fetches report
```

## 2. 任务状态

- `PENDING`
- `PROCESSING`
- `RETRYING`
- `COMPLETED`
- `FAILED`
- `CANCELLED`

状态迁移必须集中定义并测试，禁止任意代码直接改状态。

## 3. 可靠性要求

- Transactional Outbox：业务数据与待发布事件同一 DB 事务写入。
- At-least-once delivery：消费者必须幂等。
- 幂等键：由业务任务 ID 或稳定业务键生成。
- 有限重试：指数退避并加入随机抖动。
- Dead-letter：超过最大次数后进入死信并告警。
- 超时恢复：定时扫描长期 PROCESSING 的任务，按租约/心跳判断是否可恢复。
- 任务状态可查询；失败给出稳定错误码和用户可理解的提示。
- 不允许重复扣减用户额度；额度扣减应有独立账本和幂等键。

## 4. Worker 设计

- 消费消息后先校验 schema、任务归属（学员本人 / 管理员）与任务状态。
- Python Worker 不直接写核心 MySQL；结果通过 Java 内部回调提交。
- 使用消息去重键、Java 内部任务租约接口或等价机制实现任务抢占，不在 Python 中直接更新核心数据库。
- 设置模型请求超时、最大 token、并发上限和按用户限流。
- 记录 provider、model、promptVersion、rubricVersion、latency、token usage、estimated cost。
- 模型返回必须通过 JSON Schema 和业务规则校验。
- 原始作文等敏感输入不应写入普通日志。

## 5. AI Provider 抽象

定义统一接口，例如：
- `generateStructured(request, schema, options)`
- `transcribeAudio(...)`（后续）
- `embed(texts, ...)`（后续）

业务层不直接依赖某一家模型 SDK。Provider 支持超时、错误分类、重试策略、模型路由和成本统计。模型路由依据任务类型、质量、延迟、成本和健康状态。

## 6. AI 评估

建立人工标注样本集，评估：
- 维度评分一致性
- 错误识别准确性
- 建议可执行性
- 无依据内容/幻觉比例
- 延迟与单次成本
- 不同水平学习者的表现差异

Prompt、模型或评分规则升级必须跑回归集。AI 输出是学习辅助反馈，不是官方 IELTS 成绩。

## 7. AI 导师 Agent

初期采用单 Agent + 受控工具，不急于多 Agent。
工具示例：
- `get_learning_profile(userId)`
- `get_recent_practice(userId, skill, limit)`
- `get_vocabulary_due(userId, limit)`
- `propose_study_plan(userId, constraints)`

安全要求：
- Agent 不直接访问数据库；
- 每个工具调用重新做身份、角色与数据范围校验；
- 工具参数必须 schema 校验；
- 计划建议先预览，用户确认后才写入；
- 限制调用次数、时间、token 和预算；
- 工具返回最小必要数据。
