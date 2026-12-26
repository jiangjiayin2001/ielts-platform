# 交付说明 — T85 写作批改接 AI 服务（Step 1）

> 状态：历史（交付留痕，反映 2026-12-26 时点；现状以 `PROJECT_STATUS.md` / `TASK_REGISTRY.md` 为准）
> 依据：实际代码、实跑测试输出（`mvnw -o -B test`、`pnpm -w run check:python`）

- 日期：2026-12-26
- 任务：T85（DONE，Step 1）/ T88（TODO，启用与镜像联调）
- 决策记录：`docs/adr/0009-writing-review-ai-http-degrade.md`
- 状态影响：`docs/09` §1 拆成「1.1 现状（已实现）」与「1.2 目标形态（规划）」

## 1. 做了什么

### 1.1 Python（`services/ai-service`）

| 文件 | 作用 |
|---|---|
| `src/ai_service/writing/analyzer.py` | 确定性启发式打分：词数、段落数、衔接词、TTR、任务要素、常见错误表；输出字段与 Java `WritingReportDto` 逐字段对齐（camelCase） |
| `src/ai_service/writing/__init__.py` | 包导出 |
| `src/ai_service/api/writing.py` | `POST /v1/writing/review`，pydantic 校验，空正文 422 |
| `src/ai_service/main.py` | 注册 `writing_router` |
| `tests/test_writing.py` | 4 例：短文被词数封顶 ≤5.0 / ≥250 词四段 ≥6.0 / 常见错误扣语法分 / 空白正文 422 |

`LIMITATIONS_NOTE` 明确写「非官方分数」，且与 Java 规则引擎是**两套独立实现**——同一篇作文两边可能给不同分。

### 1.2 Java（`business.writing`）

| 文件 | 作用 |
|---|---|
| `domain/WritingReviewOutcome.java` | `record(report, modelId)`，构造时校验非空，保证 `model_id` 不空不假 |
| `domain/WritingReviewProvider.java` | 端口：`review(...)` + `default modelId()` + `default runReview(...)`；常量 `RULE_BASED_MODEL_ID="rule-based-v1"` |
| `domain/AiServiceWritingReviewer.java` | `RestClient` + `SimpleClientHttpRequestFactory`；超时/非 2xx/空 body/无 criteria 一律抛 `IllegalStateException`；`MODEL_ID="ai-service-heuristic-v1"` |
| `domain/DegradingWritingReviewer.java` | `@Component @Primary`：AI 优先，失败落规则，降级记 `rule-based-v1-fallback` 并打告警日志 |
| `config/WritingProviderConfiguration.java` | `@ConditionalOnProperty(app.writing.ai.enabled=true)` 才注册 AI 评审器；`base-url` 默认 `http://ai-service:8000`，`read-timeout 3s`、`connect-timeout 1s` |
| `worker/WritingReviewWorker.java` | 改调 `provider.runReview(...)`，把 `outcome.modelId()` 写入 `markCompleted`；删掉写死的 `MODEL_ID` 常量 |

### 1.3 测试（新增 9 例）

- `AiServiceWritingReviewerTest`（5）：用 `com.sun.net.httpserver.HttpServer` 起真桩，覆盖
  成功映射 + 请求体 camelCase 断言、500 抛错、`criteria` 为空拒绝、读超时抛错、`modelId` 常量。
- `DegradingWritingReviewerTest`（4）：未配置 AI → 用规则 + `rule-based-v1`；AI 正常 → 用 AI 且保留其 `modelId`；
  AI 抛错 → 规则 + `rule-based-v1-fallback`；`review(...)` 仍在（返回 DTO）。
- `WritingReviewWorkerTest` 同步改造：mock 从 `review` 改为 `runReview` 返回 `WritingReviewOutcome`。

## 2. 实跑证据

| 命令 | 结果 |
|---|---|
| `mvnw -o -B -q -DskipTests test-compile` | exit 0 |
| `mvnw -o -B test`（`services/java`） | **552 例 / 0 失败**（business-api 533 + api-gateway 19），BUILD SUCCESS；较 T84 的 543 +9 |
| `pnpm -w run check:python` | exit 0：ruff `All checks passed!` / format 14 文件 / mypy 11 文件 `no issues` / pytest **17 passed** |

过程中真实修掉的两处红灯：

1. 首次 `check:python` 失败：`analyzer.py` 一行 101 字符超 E501，且 ruff format 要求重排 2 个文件
   → 改写成括号内多行 + `ruff format .`，重跑全绿。
2. `WritingReviewWorkerTest` 仍 mock 已换签名的 `review` 且断言写死 `rule-based-v1`
   → 改 mock `runReview` + `WritingReviewOutcome`，断言改为按 `outcome.modelId()` 落库。

## 3. 没做什么（别当成已完成）

- **未重建镜像**：运行中的 `ielts-ai-service:m0-9` 没有 `writing` 路由，`ielts-business-api:m0-49` 没有 T85 类；
  即「代码已就绪，容器里还没有这条链路」。归 T88。
- **未开开关**：`compose.yaml`/env 未加 `APP_WRITING_AI_ENABLED`，默认走规则引擎，学员看到的分值不变。
- **没有 MQ/Outbox**：`docs/09` §1.2 的目标链路仍是规划，理由与代价见 ADR 0009。
- **没有真实模型**：AI 侧是确定性启发式，不含任何模型调用与成本记账。
- **未跑 e2e**：`smoke.ps1`/`vocabulary-books.ps1` 覆盖不到写作批改分支；T88 需补一个「提交→轮询→`model_id`」用例。

## 4. 回滚

纯代码新增 + 一个 worker 调用点替换：

- 关掉 `app.writing.ai.enabled`（或不配）即回到 T84 的纯规则行为；
- 若要彻底移除，删 `writing/config`、`AiServiceWritingReviewer`、`DegradingWritingReviewer`、`WritingReviewOutcome`，
  并把 worker 改回 `provider.review(...)` + 常量 `MODEL_ID`（无数据库/契约变更，不需要迁移回滚）。

## 5. T88 联调（同日后续，已跑在容器里）

之前第 3 节列的「未做」里，镜像与联调部分已在 T88 完成，其余不变：

| 项 | 结果 |
|---|---|
| 镜像 | `ielts-ai-service:m0-10`（容器内 `app.openapi()` 有 `/v1/writing/review`）、`ielts-business-api:m0-50`（镜像内 `/app/app.jar` md5 与宿主 jar 一致，含 `AiServiceWritingReviewer.class`） |
| compose | `APP_WRITING_AI_ENABLED: ${APP_WRITING_AI_ENABLED:-false}`、`APP_WRITING_AI_BASE_URL: ${APP_WRITING_AI_BASE_URL:-http://ai-service:8000}`；`business-api` 增加 `ai-network`（原先只挂 backend/data/cache，**根本连不到 ai-service**，这一条是联调才暴露的） |
| tag 对齐 | `compose.yaml`、`infra/helm/ielts-platform/values.yaml`、`scripts/kind/load-images.ps1`、`docs/07`、`AGENTS.md` 五处同步 `m0-50` / `m0-10` |
| 部署 | `docker compose up -d` → 6 容器 healthy |
| 三分支实测 | 默认 → `rule-based-v1`；`APP_WRITING_AI_ENABLED=true` → `ai-service-heuristic-v1`；`docker stop` ai-service → `rule-based-v1-fallback` 且日志有 WARN `writing_ai_review_failed_fallback_to_rules … Connect timed out`；恢复默认后再提交回到 `rule-based-v1` |
| 数据清理 | 验证产生的 4 条 `writing_reviews` 已删（`writing_reviews` 剩 1 条历史记录） |

仍**未做**：真实模型调用；把开关默认打开（产品语义变更，需产品决定）；写作链路的脚本化 e2e（当前是临时 node 探针，未入库）。

## 6. 后续同日增量（T89 / T90）

| 项 | 内容 | 证据 |
|---|---|---|
| 写作 e2e 入库 | `scripts/e2e/writing-review.ps1` 12 项（提交→轮询→4 维度→同文幂等→`model_id` 与开关一致→按 `reviewId` 自清理） | 12/12 PASS（`m0-50`、`m0-51` 各跑一次） |
| golden 回归 | `tests/golden/writing/*.md` 4 篇 + `tests/test_writing_golden.py` 6 例 | `check:python` exit 0，pytest **25 passed** |
| 长度上限 | `MAX_ESSAY_CHARS=20_000`，`essayText` `min_length=1` + `max_length` | 25k 字符 422、恰好上限 200，2 例 |
| 运行时指标 | `writing_review_completed_total{engine}` / `writing_review_processing_seconds{engine}` / `writing_review_failed_total` | 见 `docs/modules/writing.md` §5.1；m0-51 实测 completed=1、processing count=1、failed=0 |
| 镜像 | `ielts-business-api:m0-51`（worker 指标）、`ielts-ai-service:m0-11`（长度上限） | `docker compose ps` 6 healthy；smoke 30/30、vocabulary 67/67、writing 12/12 |
| 自检去噪 | `check-project.ps1` 第 4 项把两个必需的 Helm `files/` 副本判 INFO | 探针副本仍报 WARN；去掉探针后 ERROR 0 / WARN 0 / INFO 5 |

注意：`/actuator/prometheus` 受 JWT 保护（只放行 `/actuator/health`），取指标必须带 Bearer token；容器内可直接 `curl 127.0.0.1:8081/actuator/prometheus`。