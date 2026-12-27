# ADR 0009 — 写作批改接 AI 服务：HTTP 同步调用 + 规则降级（暂不上 MQ）

- 状态：Accepted（2026-12-26）
- 决策范围：`business.writing` 的评分引擎选择与 `services/ai-service` 的写作接口
- 关联任务：T85（Step 1 实现）、T88（启用与镜像联调，DONE）、T93（默认打开开关，DONE）
- 修订：2026-12-27 由 T93 更新第 3 条：开关默认值由 false 改为 true（见第 2 节第 3 条标注），其余决策不变

## 1. 背景

M3 目标是「写作批改接 AI」。此前 `business.writing` 只有 `RuleBasedWritingReviewer`（确定性规则打分），
`services/ai-service` 只有 health/metrics，两者之间没有任何调用关系。
`docs/09` 与 `docs/03` 描述的是 **Outbox → RocketMQ → Python Worker → 回调** 的目标链路，但：

- `compose.yaml` 没有 RocketMQ（也没有任何 MQ），Outbox 表不存在；
- 搭 MQ 属于基础设施级改动，会把「批改能接上 AI」这件事推迟到运维就绪之后；
- 学员侧已有 `writing_reviews` 状态机 + worker（claim 抢占、MAX_ATTEMPTS=3、退避 30s×attempt），
  等价于「有限重试 + 可恢复」的最低要求。

## 2. 决策

1. **不改基础设施**：不上 MQ、不加 Outbox。Java 侧 worker 在既有重试语义内**同步 HTTP 调用**
   `POST /v1/writing/review`（Python FastAPI）。
2. **端口先抽象再实现**：`WritingReviewProvider.runReview(...)` 返回
   `WritingReviewOutcome(report, modelId)`；`modelId` 由真正产出报告的引擎填写，worker 原样写入
   `writing_reviews.model_id`。这样「降级」不能谎报来源。
3. **默认关闭（T93 已改为默认开启）**：`AiServiceWritingReviewer` 只在 `app.writing.ai.enabled=true` 时由
   `WritingProviderConfiguration` 注册；当时默认仍走规则引擎，`model_id=rule-based-v1`。
   原始理由：换引擎会改变学员看到的分值，属于产品语义变更，必须显式开启。
   **T93 修订（2026-12-27）**：产品决定让学员直接看到启发式分值，`application.yml` 与 `compose.yaml` 的默认值改为 `true`；
   `APP_WRITING_AI_ENABLED=false` 仍是完整回退开关（实测回到 `rule-based-v1`），降级链与 `model_id` 口径不变。
4. **降级而非报错**：`DegradingWritingReviewer`（`@Primary`）先试 AI，任何 `RuntimeException`
   （连接失败、超时、非 2xx、空 body、无 criteria）都退回规则引擎并记
   `model_id=rule-based-v1-fallback`，同时打一条 `writing_ai_review_failed_fallback_to_rules` 告警日志。
   提交作文不会因为 AI 挂掉而失败。
5. **AI 侧先给确定性实现**：`ai_service/writing/analyzer.py` 用词数/段落/衔接词/TTR/常见错误表打分，
   `LIMITATIONS_NOTE` 明确「非官方分数，与 Java 规则为两套独立实现」。接入真实模型时只替换该模块内部，
   对外 schema（camelCase 与 `WritingReportDto` 逐字段对齐）不变。

## 3. 后果

- **正面**：批改链路不再依赖运维先搭 MQ；AI 挂掉时行为确定（降级 + 可追溯 `model_id`）；接真模型只改一层。
- **代价**：worker 线程在等 AI 时被占住（read-timeout 3s、`MAX_BATCH_SIZE=3`），吞吐上限受限；
  这是有意接受的——当前学员量下重试与降级比吞吐更重要。
- **已知未做**：真实模型调用、promptVersion/cost 记账、MQ 化的 at-least-once、e2e 分支验证（T88）；
  Java 规则引擎与 Python 启发式**分数可能不一致**，开启前需决定以哪套为准。

## 4. 何时推翻

出现以下任一情况时应重新评估（并新增 ADR，不改本篇正文）：

- 单批写作提交峰值让 worker 队列堆积（可观测到 PENDING 滞留）；
- 需要多模型路由、成本核算或长文本（>1 篇并发）批改；
- 需要「AI 失败也重试 AI 而不是降级」的产品要求。
