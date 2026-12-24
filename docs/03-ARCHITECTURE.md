# 03 — 系统架构与模块边界

## 1. 架构原则

- 模块化单体优先：先明确领域边界，再根据扩容、团队和发布独立性拆分。
- 同步请求只处理需要即时响应的操作；耗时 AI 工作异步执行。
- API 优先、契约优先；前后端通过 OpenAPI 协作。
- 有状态基础设施优先使用托管服务。
- 业务代码与云厂商 SDK 隔离，避免锁定单一供应商。
- 所有核心链路可观测、可追踪、可重试、可恢复。

## 2. 逻辑架构

```text
Browser / Mobile
      |
 DNS + TLS + ALB / Ingress
      |
 API Gateway (Spring Cloud Gateway, independently deployed)
      |
      +---- Java Business Application
              |-- Identity / Role (STUDENT, ADMIN)
              |-- Vocabulary
              |-- Practice (Listening / Reading)
              |-- Writing
              |-- Learning Plan / Analytics
              |-- Admin (student management, audit)
              |
              +---- MySQL / Redis
              +---- Outbox Publisher -> RocketMQ -> Python AI Worker
              +---- internal HTTP /internal/v1/** -> Python AI Service
                                                         |-- AI Gateway / Provider adapters
                                                         |-- Writing evaluator
                                                         |-- Speech pipeline (later)
                                                         |-- Agent runtime (later)
                                                         +---- Model providers

Python AI Service / Workers are internal only and have no core DB access.

Shared infrastructure:
MySQL, Redis, RocketMQ, OSS, Observability, ACR, ACK
```

## 3. 技术栈基线

| 层 | 技术 |
|---|---|
| 前端 | Vue 3 + TypeScript + Vite + Pinia + Vue Router |
| 业务服务 | Java + Spring Boot |
| API 网关 | Spring Cloud Gateway；入口层可配合 Ingress/ALB |
| AI 服务 | Python + FastAPI |
| 主数据库 | MySQL 8 |
| 缓存/短期状态 | Redis |
| 消息队列 | RocketMQ |
| 文件存储 | 阿里云 OSS |
| 容器 | Docker |
| 本地 K8s | Kind |
| 生产 K8s | 阿里云 ACK |
| 镜像 | 阿里云 ACR |
| 部署包 | Helm |
| 可观测性 | OpenTelemetry + Prometheus/Grafana/Loki 或阿里云托管方案 |

具体版本需在实施时选择仍受支持的稳定版本并锁定。

## 4. 模块职责

### Java 业务应用
- Identity：账户、认证、会话
- Authorization：两类角色（STUDENT / ADMIN）+ 数据访问边界（本人 / 管理员）
- Vocabulary：词条、收藏、生词、复习
- Practice：题目、试卷、答题、判分、错题
- Writing：作文、草稿、批改任务、报告
- Learning：目标、计划、进度、统计
- Admin：学员管理、审计查询（无机构、无班级）
- Billing：套餐、额度、账单（后续）

### Python AI 服务
- AI Provider Adapter：封装不同模型供应商
- Writing Evaluator：结构化写作反馈
- Speech Pipeline：语音转写和口语评估（后续）
- Agent Runtime：受控工具编排（后续）
- Evaluation Harness：离线样本集评估

## 5. 服务拆分策略

初期 Java 采用模块化单体，Python AI 服务独立部署；Spring Cloud Gateway 仅作为边缘组件，不属于业务领域拆分。只有出现以下证据才拆分 Java 领域模块：
- 需要独立扩容；
- 需要独立发布或故障隔离；
- 团队所有权明确；
- 数据边界和 API 契约稳定；
- 拆分收益大于网络、运维和一致性成本。

## 6. 关键数据流

- 登录：Browser → Gateway → Identity → MySQL/Redis
- 练习：Browser → Practice → MySQL → 结果响应
- 写作：Browser → Writing → MySQL + Outbox → MQ → AI Worker → AI Provider → Java 内部回调 → MySQL 报告
- 内部 AI 调用：Business API → `/internal/v1/**` → AI Service（仅集群内部）
- 文件：Browser 获取受控上传凭证 → OSS → 后端确认元数据与权限
- AI 导师：用户请求 → Agent Runtime → 权限校验工具 → 业务服务 → LLM 汇总

## 7. 弹性与故障边界

- AI 服务不可用不应阻断词汇、客观题练习等核心功能。
- MQ 暂时不可用时，Outbox 事件保留并可重发。
- Redis 不可用时，按业务风险选择降级；不能把 Redis 当作唯一持久化存储。
- OSS 上传失败必须允许重试并清理孤儿对象。
- 数据库连接池、线程池、队列长度必须有上限。
