# 写作模块（writing）

> 状态：有效
> 依据：`services/java/business-api/src/main/java/com/ielts/platform/business/writing/**`、`services/ai-service/src/ai_service/writing/**`、`V21__writing_reviews.sql`、`contracts/openapi/platform.yaml`、自动化测试
> 最后核对：2026-12-26（T85/T88）

## 1. 边界

写作模块负责：接收作文提交、排队批改、产出结构化报告、返回历史与对比。**不负责**教学评分标准本身（那在引擎里），也不负责前端渲染。

进程内边界：

```text
api/WritingReviewController        HTTP 入口（鉴权、参数校验、归属校验）
  -> service/WritingReviewService  事务边界、版本链、幂等
      -> repository/WritingReviewRepository（MyBatis）
      -> worker/WritingReviewWorker  @Scheduled 轮询 PENDING，调用引擎，写回报告
          -> domain/WritingReviewProvider（端口）
              -> DegradingWritingReviewer (@Primary)
                  -> AiServiceWritingReviewer（HTTP 调 ai-service）
                  -> RuleBasedWritingReviewer（确定性规则，兜底）
```

## 2. 数据

表 `writing_reviews`（V21 建；无 T85 迁移——引擎切换不改变表结构）：

| 列 | 用途 |
|---|---|
| `id` / `root_id` / `version` | 同一篇作文的多次修改按版本链组织：**首版 `root_id` 为 `NULL`（它的链根就是自己的 `id`）**，改写版 `root_id` 指向首版 `id`、`version` 递增 |
| `status` | `PENDING` / `PROCESSING` / `RETRYING` / `COMPLETED` / `FAILED` |
| `essay_text` / `word_count` / `content_hash` | 正文、词数、去重键 |
| `report_json` | `WritingReportDto` 序列化结果 |
| `model_id` | **谁真正产出了这份报告**：`rule-based-v1` / `ai-service-heuristic-v1` / `rule-based-v1-fallback` |
| `rubric_version` | 评分口径版本（当前 `v1`），口径变更必须升版本 |
| `attempt_count` / `next_attempt_at` / `error_message` | 重试与失败可追溯 |

## 3. 业务规则（指到方法）

1. **提交即入队**：`WritingReviewService.submit` 在一个事务里写 `PENDING` 行，立即返回 `202 + reviewId`，不同步等模型。
2. **同文幂等**：同一用户 + 同一 `content_hash` 重复提交不会新建记录，返回已有 `reviewId`（`scripts/e2e/writing-review.ps1` 有断言）。
3. **修改即新版本**：`ReviseWritingReviewRequest` 生成 `version+1` 的新行，旧版保留，供对比（`WritingComparisonDto`）。
4. **抢占式消费**：`WritingReviewWorker.pollPendingReviews` 每 2 秒取最多 3 条，`claimPending` 用条件更新抢占，避免多实例重复处理。
5. **有限重试**：`MAX_ATTEMPTS=3`，退避 `30s × attempt`（`handleFailure`），超限置 `FAILED` 并截断错误信息到 255 字符。
6. **引擎选择与降级**：`WritingReviewProvider.runReview` 返回 `WritingReviewOutcome(report, modelId)`；
   `DegradingWritingReviewer` 先试 AI，任何异常退回规则引擎并记 `rule-based-v1-fallback`。**提交不会因 AI 故障失败**。
7. **开关**：`app.writing.ai.enabled`（env `APP_WRITING_AI_ENABLED`，**默认 `true`**，T93 起）。`application.yml` 里显式给出默认值，`compose.yaml` 的 `${APP_WRITING_AI_ENABLED:-true}` 与之对齐；设成 `false` 时不注册 AI 评审器 bean，完全回到规则引擎，不需要改代码。
8. **必须声明非官方**：`WritingReportDto.confidenceOrLimitations` 必填，规则与 AI 两侧都写成「非官方分数」。
9. **正文长度上限**：ai-service 侧 `WritingReviewRequest.essayText` 有 `max_length=MAX_ESSAY_CHARS`（20000 字符），
   超限直接 422，不进入打分（真实雅思作文远低于此，超限视为客户端错误或滥用）。

## 4. 接口（事实源是契约）

| 方法与路径 | 说明 |
|---|---|
| `POST /api/v1/writing/reviews` | 提交，`202`，返回 `reviewId + status` |
| `GET /api/v1/writing/reviews/{id}` | 状态 +（完成后）`report` |
| `POST /api/v1/writing/reviews/{id}/revisions` | 同一篇的修改版，产生新版本 |
| `GET /api/v1/writing/reviews` | 我的批改列表 |
| `GET /api/v1/writing/reviews/{id}/comparison` | 与上一版对比 |
| ai-service `POST /v1/writing/review` | **内部**接口，不出平台契约；字段与 `WritingReportDto` 逐字段对齐 |

## 5. 测试证据

| 项 | 命令 | 结果 |
|---|---|---|
| 规则引擎 | `mvnw -o -B test -Dtest=RuleBasedWritingReviewerTest` | 7 例 |
| 授权与归属 | `... -Dtest=WritingReviewAuthorizationTest` | 13 例 |
| worker 重试/幂等 | `... -Dtest=WritingReviewWorkerTest` | 4 例 |
| AI 客户端（HTTP 桩） | `... -Dtest=AiServiceWritingReviewerTest` | 5 例 |
| 降级链 | `... -Dtest=DegradingWritingReviewerTest` | 4 例 |
| SQL 绑定 | `... -Dtest=WritingReviewMapperXmlBindingTest` | 7 例 |
| AI 服务 | `pnpm check:python` | `tests/test_writing.py` 6 例 + golden 回归 `tests/test_writing_golden.py` 6 例，总 **25 passed** |
| 端到端 | `pwsh scripts/e2e/writing-review.ps1 -StudentEmail … -StudentPassword …` | **19/19 PASS**（提交→轮询→4 维度→同文幂等→**改写生成 v2→轮询→两版对比 deltas**→引擎来源；默认 `model_id=ai-service-heuristic-v1`，显式 `false` 时 `rule-based-v1`，停掉 ai-service 时 `rule-based-v1-fallback`，结束时按 `reviewId` 自清理 2 条） |

### 5.1 运行时指标（Prometheus）

`WritingReviewWorker` 通过 Micrometer 暴露三个指标，端点 `GET /actuator/prometheus`（需登录，Bearer token）：

| 指标 | 类型 | 标签 | 语义 |
|---|---|---|---|
| `writing_review_completed_total` | counter | `engine`（=实际产出报告的 `model_id`） | 成功落库的批改条数；按引擎拆分，可直接回答「多少走 AI、多少走规则/降级」 |
| `writing_review_processing_seconds` | timer | `engine` | 从 claim 成功到报告落库的耗时（不含排队等待） |
| `writing_review_failed_total` | counter | 无 | 单次尝试失败数（含将重试与最终 FAILED），启动即为 0 |

实测（2026-12-26，镜像 `m0-51`，开关关闭）：提交 1 篇作文后
`writing_review_completed_total{engine="rule-based-v1"} 1.0`、`writing_review_processing_seconds_count{engine="rule-based-v1"} 1`、`writing_review_failed_total 0.0`。

## 6. 已知限制

- **AI 侧不是模型**：`ai_service/writing/analyzer.py` 是确定性启发式（词数/段落/衔接词/TTR/常见错误表），与 Java 规则是**两套独立实现**，同一篇作文可能得到不同分值。
- **没有 MQ/Outbox**：靠 worker + HTTP 同步调用 + 重试，见 `docs/adr/0009`。
- **开关默认打开（T93）**：学员看到的分值来自 ai-service 的确定性启发式（`model_id=ai-service-heuristic-v1`），ai-service 不可用时自动降级为规则引擎并记 `rule-based-v1-fallback`。它**仍不是真模型**，只是规则更细；要回退到纯规则引擎，重启 business-api 时带 `APP_WRITING_AI_ENABLED=false` 即可。
- **无真实成本/模型记账**：`model_id` 只记引擎名，不记 token、费用；条数与耗时只有聚合指标（§5.1），没有按用户/按次明细。
- **ai-service 端口不对外**：只能容器网络内访问（`ai-network`），本机调试需 `docker exec`。
