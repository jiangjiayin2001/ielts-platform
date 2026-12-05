# ADR-0001：Monorepo 与独立 API Gateway

- 状态：Accepted
- 日期：2026-12-04
- 决策人：项目负责人（用户确认）
- 相关模块：Web、API Gateway、Business API、AI Service、CI/CD

## 背景

项目包含 Vue 3 前端、Spring Boot 业务后端和 FastAPI AI 服务。三个运行时需要在同一产品迭代中保持契约、配置和部署版本一致，但现有文档对 API Gateway 是否作为独立部署单元、仓库目录如何组织尚未明确。

M0 需要打通 `Browser -> Gateway -> Java Business API` 的最小健康检查链路，同时避免过早拆分业务微服务。

## 决策

1. 采用 Monorepo，初始结构如下：

```text
apps/
  web/
services/
  java/
    pom.xml
    api-gateway/
    business-api/
  ai-service/
contracts/
  openapi/
  async/
infra/
  docker/
  compose/
  kind/
  helm/
  scripts/
docs/
  adr/
```

2. `apps/web` 是唯一的 Vue 前端工程。
3. `services/java` 是 Maven 聚合工程，包含 `api-gateway` 和 `business-api` 两个可独立部署的 Java 运行单元。
4. `business-api` 保持模块化单体，不按业务领域拆成微服务。
5. `api-gateway` 使用 Spring Cloud Gateway，作为 API 边缘组件独立部署，不承载业务规则。
6. `services/ai-service` 是独立的 Python/FastAPI 工程；未来 AI Worker 复用同一代码库和镜像，通过不同启动命令部署。
7. 公网路由为：

```text
Browser
  -> ALB / Ingress
     -> /       -> web
     -> /api/*  -> api-gateway -> business-api
```

8. Python AI 服务不通过公网 Ingress 暴露，只能由 Java Business API 或集群内部消费者访问。
9. Spring Boot 与 Spring Cloud 版本必须来自官方兼容版本组合，并通过 BOM 统一管理；具体版本在 Java 工程初始化时锁定。
10. Maven Wrapper、pnpm lockfile、Python 依赖锁和 Docker 基础镜像摘要共同保证构建可复现。

## 候选方案

### 方案 A：多仓库

- 前端、Java、Python 分别建仓库。
- 优点是完全独立发布。
- 缺点是 M0 阶段契约、配置、CI 和本地启动成本过高，版本容易漂移，不符合当前团队规模。

### 方案 B：Gateway 内嵌到 Business API

- 优点是不增加部署单元。
- 缺点是边缘路由与业务应用生命周期耦合，未来认证、限流和入口策略无法独立演进。

### 方案 C：Ingress 直接路由到 Business API

- 优点是最简单。
- 缺点是 M0 无法验证独立 Gateway，且后续引入统一入口策略时需要调整部署拓扑和前端约定。

### 采用方案

采用 Monorepo、独立 Spring Cloud Gateway 和模块化单体 Business API 的组合。

## 理由

- 三种运行时共享契约、文档、CI 和环境配置，降低跨仓库同步成本。
- Java 的两个运行单元同属一个 Maven 聚合工程，可以统一依赖和插件版本，但不要求拆成业务微服务。
- 独立 Gateway 为认证、限流、路由和入口可观测性保留清晰边界。
- 同一套镜像和 Helm Chart 可从本地 Compose 迁移到 Kind 和 ACK，减少环境差异。

## 影响

- 正面影响：契约和版本集中管理；入口职责清晰；本地到云端部署路径一致。
- 负面影响：M0 多一个 Gateway 部署单元；Java 构建和 Helm Chart 需要管理两个 Java 镜像。
- 迁移/兼容性：当前仓库尚无应用代码，无迁移成本。
- 安全/隐私：Python 服务不暴露公网；Gateway 不替代 Business API 自身的权限和租户校验。
- 运维成本：Gateway 需要独立健康检查、日志、指标和资源限制，但低于拆出多个业务微服务。

## 验证方式

- M0 从浏览器经 Ingress/Vite 代理访问 `/api/v1/health`，请求由 Gateway 转发至 Business API。
- Gateway 与 Business API 分别通过 lint、测试和构建。
- Kind 中只使用一个 umbrella Helm Chart 部署四个应用运行单元。
- 后续所有 API 变更同步更新 `contracts/openapi`。