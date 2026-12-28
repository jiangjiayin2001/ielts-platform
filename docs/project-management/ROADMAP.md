# ROADMAP — 分阶段实施路线

> 状态：规划（阶段目标，不代表已实现）
> 依据：`docs/project-management/PROJECT_STATUS.md`（现状）与 `docs/project-management/TASK_REGISTRY.md`（任务）
> 最后核对：2026-12-26
> 迁移说明：原 `docs/11-ROADMAP.md` 于 2026-12-26 迁至本路径，编号 11 冻结不复用。

## M0 工程骨架与最小部署链路 —— 已完成

- Monorepo、四服务（web / gateway / business-api / ai-service）、统一配置、健康检查、traceId、Compose、CI 门禁。
- 证据：`compose.yaml` 七容器可起；`scripts/ci-check.mjs` 存在（python 段见 T81）。

## M1 身份、角色与管理后台 —— 已完成

- 注册/登录/刷新/登出/`/me`，`STUDENT` + `ADMIN` 两角色，管理员学员管理（脱敏/分页/启停/审计/导出限额）。
- 越权矩阵：`VocabularyAuthorizationTest`、`AdminStudentApiMockMvcTest` 覆盖「A 的令牌访问 B 的数据必须失败」。
- 遗留：无。

## M2 学习核心功能 —— 基本完成（详见 TASK_REGISTRY）

- 词汇：**已完成**（词书门禁、每书计划、四类任务、FSRS、四题型、生词本、统计、自建词书 T71）。剩余 T72 软删除（需拍板）、T79 旧端点下线（需拍板，ADR 0008）。
- 练习：**已完成**（题库/试卷/开练/判分/历史/错题/机考外壳；T84 接口已收敛为 `/admin/question-sets` 单套）。
- 学习目标与仪表盘：**已完成**（`learning_goals` + `dashboard`；T80 已修今日词汇数）。
- 验收标准「设目标 → 练题 → 看错题 → 看统计」：可走通，自动化证据见 `TASK_REGISTRY.md` §3。

## M3 AI 写作批改 —— 进行中（Step 1 已落地：可选 AI 服务 + 规则降级）

- 现状（2026-12-26）：`writing` 包 34 个类 + `writing_reviews` 表；评分默认来自确定性规则引擎；
  ai-service 已有 `POST /v1/writing/review`（**仍是确定性启发式，不是模型**），Java 侧
  `DegradingWritingReviewer` 先试 AI、失败退回规则并记 `model_id=rule-based-v1-fallback`。
  开关 `APP_WRITING_AI_ENABLED` 自 T93 起默认 **true**（默认启发式 / 显式 false 走规则 / AI 不可用降级），三分支均已实测。
- 已完成：引擎端口抽象、AI 客户端（超时/非 2xx/空 body 失败）、降级链、`model_id` 真值落库、
  写作 e2e 12 项（`scripts/e2e/writing-review.ps1`）、运行时指标（T89：`writing_review_completed_total{engine}` /
  `writing_review_processing_seconds{engine}` / `writing_review_failed_total`）。
- 待建（按优先级）：
  1. 真实模型接入（替换 `ai_service/writing/analyzer.py` 内部，保持对外 schema）＋ 成本/延迟记账；
  2. 质量回归样本集（人工标注，评估一致性/幻觉/可执行性）与 promptVersion/rubricVersion 治理；
  3. 决定是否把开关默认打开（产品语义：学员看到的分值会变）——需产品拍板；
  4. 只在出现吞吐证据时才引入 Outbox/Outbox 表/MQ（见 `docs/adr/0009` §4）；接入前先给 `writing_review_failed_total`
     配告警阈值（当前仅暴露、未设告警）。
- 注意：`docs/09-ASYNC-AI-WORKFLOWS.md` 的 §1.2 目标链路与 `docs/03` 的目标态仍属**规划**，当前没有 RocketMQ。

## M4 口语与 AI 导师 —— 未开始

- 音频上传/转写、口语评分、学习画像、RAG 资料管线、受控工具 Agent。
- 现状只有 `assets` 上传（本地卷）与 `vocab-audio` 静态发音，无转写与评分。

## M5 生产化与商业化 —— 未开始

- 套餐/订阅/额度、ACK/ACR/RDS/OSS、监控告警、备份恢复、压测与故障演练、运营审计导出审批。
- 现状：仅本地 Compose + kind + Helm chart；`docs/08-ALIYUN-DEPLOYMENT.md` 为规划稿。

## 阶段推进规则

1. 一次只做一个 `TASK_REGISTRY.md` 里的任务，先取证再动代码。
2. 每个任务的完成定义见 `AGENTS.md` §6（含必跑命令）。
3. 阶段状态只在本文件与 `PROJECT_STATUS.md` 两处维护，历史流水进 `docs/backlog/board.md`。
