# 11 — 分阶段实施路线

## M0：工程骨架与最小部署链路

目标：建立可持续开发的工程，不做完整业务。

任务：
- 检查仓库现状，确认是否新建 Monorepo。
- 创建 Vue、Spring Cloud Gateway、Spring Boot、FastAPI 基础工程。
- 建立统一配置、健康检查、日志与 traceId。
- 建立 Dockerfile 和本地 Docker Compose。
- 建立 Kind 集群与最小 Helm Chart。
- 建立 CI：lint、test、build。
- 打通 Browser → Gateway → Java API 的最小链路；AI 服务提供健康检查。

验收：
- 新开发者按 README 可启动。
- Web、API Gateway、Business API、AI Service 均可构建。
- Docker Compose 可启动必要依赖。
- Kind 中可部署并访问最小服务。
- CI 在 PR 上运行。

## M1：身份、租户与权限

- 注册、登录、刷新、登出
- 个人空间和 tenant context
- RBAC 与数据范围
- 审计日志
- 跨租户测试

验收：关键接口完成认证和租户隔离自动化测试。

## M2：学习核心功能

- 学习目标
- 词汇、收藏、生词本、复习
- 听力/阅读题库与练习
- 客观题判分、错题和基础统计

验收：学习者能完成一条端到端学习流程。

## M3：AI 写作批改

- 写作编辑和草稿
- AI task、Outbox、MQ、Worker
- Provider 抽象与 Mock Provider
- 结构化报告
- 任务状态查询、重试和死信
- AI 质量回归样本集

验收：模型暂不可用时任务状态正确；恢复后可完成；重复消息不重复产出。

## M4：口语与 AI 导师

- 音频上传与转写
- 口语反馈
- 学习画像
- RAG 资料管线
- 单 Agent 受控工具

验收：工具访问遵循用户权限；AI 输出可追踪、可评估。

## M5：机构与生产化

- 机构、班级、教师、学生
- 套餐、额度、账单
- 生产 ACK、ACR、RDS、Redis、OSS
- 监控告警、备份恢复、压测和故障演练

验收：完成 staging 验证、生产发布与回滚演练。

## 每阶段 Codex 执行方式

一次只选择一个小任务：
1. 先分析现有代码和相关文档；
2. 给出实现计划、文件清单、风险；
3. 等用户确认；
4. 实施；
5. 运行测试；
6. 汇报真实结果与未完成项。
