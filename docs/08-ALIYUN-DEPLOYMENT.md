# 08 — 阿里云生产部署方案

> 状态：规划
> 依据：实际代码、Flyway 迁移、`contracts/openapi/platform.yaml`、自动化测试
> 最后核对：2026-12-26

## 1. 目标架构

```text
Users
  |
DNS + HTTPS
  |
Alibaba Cloud ALB / ACK Ingress
  |
ACK Kubernetes Cluster
  |-- web deployment
  |-- business-api deployment
  |-- ai-service deployment
  |-- ai-worker deployment
  |
  +-- ACR (container images)
  +-- RDS MySQL
  +-- Redis
  +-- RocketMQ
  +-- OSS
  +-- KMS / Secrets
  +-- Logs / Metrics / Alerts
```

实际产品组合、地域、版本和计费以阿里云当前控制台及官方文档为准。

## 2. 环境隔离

至少区分：
- local：开发机
- test：自动化测试
- staging：预生产验证
- production：生产

生产与非生产环境应尽量隔离账号/权限、网络、数据库和密钥。不要让测试环境连接生产数据库。

## 3. 网络

- 使用 VPC 和私有子网部署应用与数据库。
- RDS/Redis/MQ 不直接暴露公网。
- 仅入口层开放必要的公网端口（通常 HTTPS 443；HTTP 80 可用于跳转）。
- 安全组按来源和端口最小开放。
- ACK Pod 到 RDS、Redis、MQ 的访问使用私网地址和最小权限账号。
- 明确 NAT、出站访问、镜像拉取和模型供应商 API 的网络策略。

## 4. 镜像与部署

1. CI 执行 lint、test、build、依赖/镜像安全扫描。
2. 构建带不可变版本标签的镜像（commit SHA 或 release tag）。
3. 推送到 ACR。
4. Helm values 按环境管理副本数、资源、探针和 Secret 引用。
5. 部署到 staging，运行 smoke tests。
6. 人工批准后部署 production。
7. 监控错误率、延迟、任务积压和资源使用。
8. 失败时回滚 Helm release；数据库变更必须兼容回滚策略。

禁止使用浮动 `latest` 标签作为生产发布依据。

## 5. Kubernetes 要求

- Deployment 管理无状态应用。
- Service 提供集群内服务发现。
- Ingress/ALB 管理入口流量和 TLS。
- ConfigMap 放非敏感配置，Secret 或密钥服务管理敏感配置。
- 设置 requests/limits、探针、滚动更新策略和 PodDisruptionBudget（适用时）。
- HPA 依据 CPU/内存或自定义指标扩缩容。
- AI Worker 可依据队列积压/处理时延设计扩缩容。
- 为关键服务设置优雅关闭与请求排空。

## 6. 有状态服务

优先使用托管 RDS、Redis、RocketMQ 和 OSS。数据库备份、时间点恢复、跨可用区能力和恢复目标需根据业务要求选择并演练。不要把容器本地文件系统作为持久数据存储。

## 7. 上线前检查

- 域名、证书、TLS、DNS 已验证
- 数据库私网访问和最小权限账号已验证
- 密钥不在镜像或 Git 历史中
- 备份策略已启用并做恢复演练
- 日志、指标、告警可用
- 限流、超时、重试和熔断策略已验证
- 资源 requests/limits 与容量规划有依据
- 发布和回滚流程演练完成
- 隐私政策、用户协议、内容版权与数据处理要求完成审查
