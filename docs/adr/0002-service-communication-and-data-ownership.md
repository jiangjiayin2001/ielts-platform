# ADR-0002：Java/Python 服务通信与数据所有权

- 状态：Accepted
- 日期：2026-12-04
- 决策人：项目负责人（用户确认）
- 相关模块：Business API、AI Service、AI Worker、MySQL、RocketMQ、安全管理

## 背景

原架构文档将 MySQL 描述为 Java 和 Python 共享的基础设施，并暗示 Python Worker 可以直接写入 AI 报告和任务状态。这与模块化单体、数据库迁移所有权、多租户过滤和服务边界存在冲突。

同时，文档尚未明确 Java 与 Python 的同步调用路径、异步事件链路、内部认证方式和结果回写责任。

## 决策

1. Java Business API 是核心 MySQL 数据的唯一写入者。
2. 核心业务表由 Business API 拥有，使用 Flyway 管理迁移。
3. Python AI Service/Worker 不持有核心业务数据库凭据，不直接读写核心 MySQL schema。
4. 短耗时内部操作可以通过内部 HTTP 调用：

```text
Java Business API -> http://ai-service:8000/internal/v1/**
```

5. 内部 HTTP API 不进入公网 Ingress，只允许集群内部访问。
6. 服务间调用使用独立服务身份认证；生产环境优先使用 mTLS 或受控服务令牌，并设置连接超时、读取超时、重试边界和 trace 透传。
7. 写作批改等耗时任务使用异步链路：

```text
Java 在业务事务内写 Outbox
  -> Outbox Publisher
  -> RocketMQ
  -> Python AI Worker
  -> AI Provider
  -> Python 校验结构化结果
  -> Java 内部结果回调 API
  -> Java 事务性写报告并更新任务状态
```

8. 推荐的 AI 结果回调契约为 `POST /internal/v1/ai-tasks/{taskId}/result`，最终路径和 schema 在 M3 API 契约评审时确认。
9. Python 回调必须携带稳定任务标识、租户上下文、traceId 和幂等键；Java 必须重新校验任务、租户、状态迁移和结果 schema。
10. M0 只验证 AI Service 的健康检查，不实现内部业务 API、RocketMQ、Outbox 或 AI Provider。

## 候选方案

### 方案 A：Python 直接写核心 MySQL

- 实现看似简单。
- 但会绕过 Java 领域规则、Flyway 所有权和统一租户过滤，并产生跨语言 schema 耦合，因此拒绝。

### 方案 B：Python 维护独立 AI 数据库

- 可以解耦核心 schema，但会引入跨数据库一致性、任务状态同步和额外运维成本。
- M0-M3 没有足够证据证明需要独立数据所有权，因此暂不采用。

### 方案 C：同步 HTTP 完成全部 AI 调用

- 会令浏览器请求长时间占用连接，并放大模型超时和故障影响，不符合异步批改要求，因此只用于短耗时内部操作。

### 采用方案

采用 Java 数据所有权、内部同步 HTTP、RocketMQ 异步事件和 Java 结果回调的组合。

## 理由

- 保持核心业务的一致性和租户隔离由同一服务负责。
- Python 继续专注于模型调用、结构化输出和 AI 能力演进。
- Outbox + RocketMQ 提供业务事务与消息发布之间的可靠衔接。
- Java 内部回调 API 可以复用现有鉴权、校验、审计和状态机。

## 影响

- 正面影响：边界清晰；迁移所有权单一；租户过滤集中；Python 无核心数据库权限。
- 负面影响：Java 需要维护内部回调 API；M3 需要实现幂等、状态机和重试。
- 迁移/兼容性：当前无数据库或代码，无迁移成本。
- 安全/隐私：内部 API 必须使用服务身份认证和网络策略；不得记录完整作文、音频或模型密钥。
- 运维成本：需要维护内部 API 契约、MQ 死信和重复回调监控。

## 验证方式

- M0 验证 AI Service 只在 Compose/Kubernetes 内部暴露健康检查。
- M3 增加重复回调测试，确保不会重复生成报告或更新状态。
- 增加跨租户回调测试，拒绝 taskId 与租户不匹配的请求。
- 增加 schema 校验、状态迁移、超时恢复和死信测试。
- 通过 Kubernetes NetworkPolicy 或等价机制限制 AI Service 的网络入口。