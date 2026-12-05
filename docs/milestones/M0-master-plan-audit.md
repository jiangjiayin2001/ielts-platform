# IELTS Platform M0 全量路线图审计与总执行计划准备

- 审计日期：2026-12-05
- 审计模式：只读检查
- 审计对象：当前仓库、里程碑文档、架构与 ADR、Docker Compose、应用配置、CI 和现有运行状态
- 审计结论性质：为后续 M0 Master Prompt 提供事实基线，不代表任何里程碑完成验收
- 本次唯一允许新增文件：`docs/milestones/M0-master-plan-audit.md`

## 0. 审计边界与方法

### 0.1 已读取的项目资料

- 根目录 `CODEX.md`
- 根目录 `README.md`
- `docs/milestones/README.md`
- `docs/milestones/M0-3.3-docker-compose.md`
- `docs/milestones/M0-4.1-database-foundation.md`
- `docs/milestones/M0-4.2.2-mysql-initialization.md`
- `docs/milestones/M0-4.3-acceptance-report.md`
- `docs/milestones/M0-4.4-acceptance-report.md`
- `docs/adr/0001-monorepo-and-gateway.md`
- `docs/adr/0002-service-communication-and-data-ownership.md`
- `docs/03-ARCHITECTURE.md`
- `docs/04-DATABASE-DESIGN.md`
- `docs/05-API-CONTRACTS.md`
- `docs/07-DEV-ENVIRONMENT.md`
- `docs/08-ALIYUN-DEPLOYMENT.md`
- `docs/09-ASYNC-AI-WORKFLOWS.md`
- `docs/10-TESTING-QUALITY.md`
- `docs/11-ROADMAP.md`
- 根目录 `compose.yaml`、`.env.example`、`.gitignore`、`.dockerignore`、`.tool-versions`
- 根目录 `package.json`、`pnpm-workspace.yaml`、`pnpm-lock.yaml`
- `.github/workflows/ci.yml`、`scripts/ci-check.mjs`
- Java 父 POM、两个 Java 模块 POM 和 `application.yml`
- Web、AI Service、四个 Dockerfile、Nginx 配置
- 当前源码、测试目录和 OpenAPI 契约
- Docker Compose 当前容器、网络、Volume 和端口状态
- MySQL 当前数据库、表、账号与授权状态（只读查询）

### 0.2 缺失资料

- 根目录 `AGENTS.md` 不存在。
- `docs/project/CODEX-OPERATING-MANUAL.md` 不存在。
- `docs/adr/` 只有 ADR-0001 和 ADR-0002。
- 当前仓库没有 M0-4.5 以后的实施文档或验收报告。
- 当前不存在 Flyway 迁移目录和迁移脚本。

### 0.3 证据口径

本报告将以下状态严格区分：

- **文档状态**：里程碑文件中当前记录的文本。
- **实际实现状态**：仓库源码、配置、运行容器和现有执行证据能够支持的状态。
- **正式验收状态**：现有文档是否明确记录为 `ACCEPTED`。
- **运行时验证状态**：是否有当前或可追溯的实际运行证据。

本次没有重新运行全部测试，也没有执行会写入仓库、数据库或 Docker 资源的验收。报告中引用的历史测试结果均明确标为已记录证据，不合并为本次新测试。

---

## 1. M0 总体目标

### 1.1 详细里程碑路线图定义

`docs/milestones/README.md` 对 M0 的定义是：

> 建立统一、稳定、可测试、可容器化、可持续扩展的工程基础。

该文档把 M0 展开为八个顶层阶段：

1. 架构基线与技术选型。
2. Monorepo 与四服务工程初始化。
3. Docker 容器化。
4. MySQL 数据库接入。
5. Redis 接入与缓存基础设施。
6. 统一配置与密钥管理。
7. 日志、追踪与监控。
8. 自动化测试与 CI/CD 完善。

其核心不包含完整 IELTS 业务功能，而是为后续 M1-M5 建立可继续开发、测试、部署和运维的基础。

### 1.2 总体路线图对 M0 的并行定义

`docs/11-ROADMAP.md` 将 M0 定义为“工程骨架与最小部署链路”，包括：

- Vue、Spring Cloud Gateway、Spring Boot、FastAPI 基础工程。
- 统一配置、健康检查、日志与 traceId。
- Dockerfile 和本地 Docker Compose。
- Kind 集群与最小 Helm Chart。
- CI 的 lint、test、build。
- Browser → Gateway → Java API 最小链路。
- AI Service 健康检查。
- 新开发者按 README 可启动。
- Kind 中可部署并访问最小服务。
- CI 在 PR 上运行。

### 1.3 当前可确认的 M0 目标边界

综合现有资料，M0 至少应交付：

- 可独立构建和测试的 Web、Gateway、Business API、AI Service。
- 可复现的本地 Docker Compose 运行环境。
- MySQL 基础设施、Flyway 迁移能力、最小权限和持久化。
- Redis 基础设施和明确的降级边界。
- 配置、Secret、日志、追踪和监控基础。
- 全工程测试、镜像构建检查和 CI 质量门禁。
- Browser → Gateway → Business API 健康链路。
- AI Service 独立健康能力，不接入核心 MySQL。
- 明确的服务网络边界和数据所有权。

Kind/Helm 是否属于当前实际 M0 执行范围存在文档冲突，见第 8 节。本报告不自行裁决。

---

## 2. M0 完整里程碑清单

### 2.1 计数口径

- M0 共有 **8 个顶层阶段**：M0-1、M0-2、M0-3、M0-4、M0-5、M0-6、M0-7、M0-8。
- 按可执行叶子阶段计算，共有 **18 个子阶段**。
- M0-3 的内部叶子为 M0-3.1、M0-3.2、M0-3.3。
- M0-4 的内部叶子为 M0-4.1、M0-4.2.1、M0-4.2.2、M0-4.3.1、M0-4.3.2、M0-4.4、M0-4.5、M0-4.6、M0-4.7。
- 顶部总表中的 M0-4.3 是聚合阶段，实际实施和验收按 M0-4.3.1、M0-4.3.2 记录。

### 2.2 顶层阶段状态

| 顶层阶段 | 目标 | 当前状态 | 依赖 | 证据文件 |
| --- | --- | --- | --- | --- |
| M0-1 | 架构、技术选型、服务边界和 ADR 基线 | ACCEPTED | 无 | `docs/milestones/README.md`、`docs/adr/*`、`docs/03-ARCHITECTURE.md` |
| M0-2 | Monorepo 与四服务工程初始化 | ACCEPTED | M0-1 | 根工程配置、四个应用工程、`scripts/ci-check.mjs` |
| M0-3 | Dockerfile、镜像构建、Compose 编排与网络隔离 | ACCEPTED | M0-2 | `compose.yaml`、四个 Dockerfile、`M0-3.3-docker-compose.md` |
| M0-4 | MySQL、JDBC、Flyway、健康故障与备份恢复 | IN_PROGRESS | M0-3.3 | `compose.yaml`、初始化脚本、Java 配置、M0-4.x 文档 |
| M0-5 | Redis 接入与缓存基础设施 | NOT_STARTED | M0-3.3、M0-4 基础设施稳定 | `docs/milestones/README.md` |
| M0-6 | 统一配置与密钥管理 | NOT_STARTED | M0-4.4、M0-5 | `docs/milestones/README.md`、`.env.example`、现有 Secret 挂载 |
| M0-7 | 日志、追踪与监控 | NOT_STARTED | M0-4.5-M0-4.7、M0-5、M0-6 | `docs/milestones/README.md` |
| M0-8 | 自动化测试与 CI/CD 完善 | NOT_STARTED | M0-7 及全部先序技术阶段 | `.github/workflows/ci.yml`、现有测试与构建配置 |

### 2.3 叶子子阶段状态

| 叶子阶段 | 目标摘要 | 当前状态 | 依赖 | 证据文件或实现 |
| --- | --- | --- | --- | --- |
| M0-1 | 架构基线与技术选型 | ACCEPTED | 无 | `docs/03-ARCHITECTURE.md`、ADR-0001、ADR-0002 |
| M0-2 | Monorepo 与四服务初始化 | ACCEPTED | M0-1 | `apps/web`、`services/java`、`services/ai-service`、OpenAPI |
| M0-3.1 | Docker 环境与容器化设计 | ACCEPTED | M0-2 | `docs/milestones/README.md` |
| M0-3.2 | 四个 Dockerfile 与镜像构建 | ACCEPTED | M0-3.1 | 四个 Dockerfile、Nginx 配置、现有镜像 |
| M0-3.3 | Compose 编排、网络与运行验证 | ACCEPTED | M0-3.2 | `compose.yaml`、`docs/milestones/M0-3.3-docker-compose.md` |
| M0-4.1 | 数据库基础架构设计 | IMPLEMENTED / 等待最终验收（文档使用非标准文本） | M0-3.3 | `docs/milestones/M0-4.1-database-foundation.md` |
| M0-4.2.1 | MySQL 官方镜像核验 | IMPLEMENTED / 等待最终验收（文档使用非标准文本） | M0-4.1 | `mysql:8.4@sha256:dda33f32f0a2dce4cdbf3ffc3ea4db2a99d8f3fa4f22ad41986995f5b9fa46e5` |
| M0-4.2.2 | 初始化、账号权限和 Secret 设计 | IMPLEMENTED | M0-4.2.1 | `docs/milestones/M0-4.2.2-mysql-initialization.md`、初始化脚本、预检查脚本 |
| M0-4.3.1 | MySQL Compose 配置接入 | IMPLEMENTED | M0-4.2.2 | `compose.yaml`、`infra/mysql/init/01-create-database-and-accounts.sh`、`scripts/check-mysql-secrets.ps1` |
| M0-4.3.2 | MySQL 运行时、权限、网络和持久化验证 | IMPLEMENTED | M0-4.3.1 | `docs/milestones/M0-4.3-acceptance-report.md` |
| M0-4.4 | Java JDBC、HikariCP、数据库 readiness | IMPLEMENTED | M0-4.3.2 | Business API POM、`application.yml`、数据库配置/健康类、M0-4.4 报告 |
| M0-4.5 | Flyway 数据库迁移体系 | NOT_STARTED | M0-4.4 | 当前无 Flyway 依赖、无迁移目录、无 `flyway_schema_history` |
| M0-4.6 | 数据库健康检查与故障处理 | NOT_STARTED | M0-4.5，部分能力已在 M0-4.4 验证 | 当前有 readiness 实现，但阶段验收未完整执行 |
| M0-4.7 | 数据库备份与恢复 | NOT_STARTED | M0-4.5 | 当前无备份/恢复脚本和文档 |
| M0-5 | Redis 接入与缓存基础设施 | NOT_STARTED | M0-3.3，建议在 M0-4 稳定后实施 | 当前 Compose 无 Redis 服务 |
| M0-6 | 统一配置与密钥管理 | NOT_STARTED | M0-4.4、M0-5 | 当前配置和 Secret 分散在 Compose、application.yml、`.env.example` |
| M0-7 | 日志、追踪与监控 | NOT_STARTED | M0-4.5-M0-4.7、M0-5、M0-6 | 当前只有 Request ID/Trace ID 基础，没有完整可观测性体系 |
| M0-8 | 自动化测试与 CI/CD 完善 | NOT_STARTED | M0-7 及所有先序阶段 | `.github/workflows/ci.yml` 仅覆盖 Web、Java、Python、OpenAPI |

### 2.4 状态统计

| 统计口径 | 数量 | 阶段 |
| --- | ---: | --- |
| 正式 `ACCEPTED` 的叶子阶段 | 5 | M0-1、M0-2、M0-3.1、M0-3.2、M0-3.3 |
| 已实施但尚未正式验收的叶子阶段 | 6 | M0-4.1、M0-4.2.1、M0-4.2.2、M0-4.3.1、M0-4.3.2、M0-4.4 |
| 尚未开始的叶子阶段 | 7 | M0-4.5、M0-4.6、M0-4.7、M0-5、M0-6、M0-7、M0-8 |
| 合计 | 18 | 全部叶子阶段 |

### 2.5 路线图边界问题核对

| 问题 | 是否存在明确 M0 依据 | 审计结论 |
| --- | --- | --- |
| M0 是否包含本地开发环境完善 | 有间接依据 | M0-2 要求 README 和开发环境文档；M0-6 要求统一配置。没有独立“本地开发环境”叶子阶段，验收通过 README 可启动、配置清晰和统一检查命令体现 |
| M0 是否包含 Ubuntu 部署 | 否 | Ubuntu 生产部署属于 M5；M0 只要求 Docker Compose 本地运行，Kind/Helm 另见范围冲突 |
| M0 是否包含生产部署准备 | 部分 | M0-6 包含生产配置检查清单和 Secret 规范；实际生产 ACK/ACR/RDS、TLS、生产 Secret Manager 和发布属于 M5 |
| M0 是否包含 Git 首次提交 | 未明确列为独立任务 | 当前仓库无 commit；M0-8 的远端 CI 验证隐含需要提交和 remote，必须由用户另行授权 |
| M0 是否包含远端 GitHub Actions 验证 | 是 | M0-8 明确要求“验证 GitHub Actions 远端 CI”，当前 NOT_STARTED |
| M0 是否包含端到端测试 | 是，范围有限 | M0-3/ADR 要求 Browser → Gateway → Business API 最小 HTTP 链路；M0-8 要求跨服务集成测试。完整 IELTS 浏览器业务流程不属于 M0 |
| M0 是否有最终验收阶段 | 无单独立项节点 | 各阶段有验收标准，`docs/11-ROADMAP.md` 有 M0 总体验收描述，但没有统一的 M0 Final Acceptance 叶子阶段或模板文件 |
当前最近一个尚未完成的叶子阶段是 **M0-4.5：Flyway 数据库迁移体系**。

当前“正在进行”的顶层阶段是 M0-4；M0-5 至 M0-8 尚未开始。

---

## 3. 已完成工作和实际实现证据

### 3.1 M0-1 与 M0-2 基线

实际存在并相互吻合的内容：

- Monorepo 目录：
  - `apps/web`
  - `services/java/api-gateway`
  - `services/java/business-api`
  - `services/ai-service`
  - `contracts/openapi`
  - `docs`
- Java 父 POM 聚合两个 Java 模块。
- Web 使用 Vue 3、Vite、TypeScript。
- AI Service 使用 FastAPI。
- OpenAPI 当前只有 `/api/v1/health`。
- 根目录提供 pnpm Workspace、Maven Wrapper、uv 配置和统一检查脚本。
- ADR-0001 明确 Monorepo、独立 Gateway。
- ADR-0002 明确 Business API 是核心 MySQL 唯一访问者，AI Service 不直接访问核心数据库。

当前技术版本与文档基本一致：

| 组件 | 当前证据 |
| --- | --- |
| Java | JDK 21 配置 |
| Spring Boot | 父 POM `4.2.0` |
| Spring Cloud | 父 POM `2026.0.0` |
| Maven Wrapper | `3.9.4` |
| Vue | `3.5.47` |
| Vite | `8.4.1` |
| TypeScript | `6.0.3` |
| Node.js | `24.19.0` |
| pnpm | `11.25.0` |
| Python | `3.12.16` |
| FastAPI | `0.165.1` |
| MySQL | `8.4.13` 实际运行版本 |

### 3.2 四个应用服务实现

| 服务 | 当前实现 | 未实现范围 |
| --- | --- | --- |
| Web | Vue 欢迎页、基础测试、Docker/Nginx 配置 | 没有 Pinia、Vue Router、认证页面或业务页面 |
| API Gateway | `/api/**` 路由、Actuator liveness/readiness | 没有认证、限流、公开 AI 路由或业务 API |
| Business API | `/api/v1/health`、Request ID、JDBC、HikariCP、数据库 readiness | 没有 Repository、Entity、正式业务表或完整业务接口 |
| AI Service | `/health/liveness`、`/health/readiness`、Request ID 中间件 | 没有 AI Provider、模型调用、Agent、数据库连接或 Java 内部业务调用 |

Business API 实际配置：

- JDBC URL：`jdbc:mysql://mysql:3306/ielts_platform`
- 用户名：`ielts_app`
- Driver：`com.mysql.cj.jdbc.Driver`
- 连接池：HikariCP
- 最大连接数：5
- 最小空闲连接：1
- 连接超时：5000 ms
- 校验超时：3000 ms
- 数据库密码来源：Config Tree + `/run/secrets/spring.datasource.password`
- Liveness：不依赖数据库
- Readiness：包含 `databaseReadiness` 和数据库 `SELECT 1`

当前 Maven 依赖中：

- 已存在 `spring-boot-starter-jdbc`。
- 已存在 `mysql-connector-j`。
- 不存在 Flyway 依赖。
- Gateway 没有数据库依赖。
- AI Service 没有数据库依赖。

### 3.3 Docker Compose 实际状态

当前 `compose.yaml` 包含五个服务：

1. `web`
2. `api-gateway`
3. `mysql`
4. `business-api`
5. `ai-service`

当前运行状态为五个容器全部 healthy：

| 服务 | 镜像 | 当前状态 | 宿主机发布 |
| --- | --- | --- | --- |
| web | `ielts-web:m0-3.2` | Up (healthy) | `5173:8080` |
| api-gateway | `ielts-api-gateway:m0-3.2` | Up (healthy) | 无 |
| mysql | `mysql:8.4@sha256:dda33f32f0a2dce4cdbf3ffc3ea4db2a99d8f3fa4f22ad41986995f5b9fa46e5` | Up (healthy) | 无 |
| business-api | `ielts-business-api:m0-3.2` | Up (healthy) | 无 |
| ai-service | `ielts-ai-service:m0-3.2` | Up (healthy) | 无 |

当前实际网络成员关系经 Docker inspect 确认：

| 服务 | 实际网络 |
| --- | --- |
| web | `ielts-platform_edge-network` |
| api-gateway | `ielts-platform_edge-network`、`ielts-platform_backend-network` |
| business-api | `ielts-platform_backend-network`、`ielts-platform_data-network` |
| mysql | `ielts-platform_data-network` |
| ai-service | `ielts-platform_ai-network` |

当前实际网络属性：

- `backend-network`：internal。
- `ai-network`：internal。
- `data-network`：internal。
- `edge-network`：bridge，用于 Web → Gateway。

当前 Named Volume：

- `ielts-platform_mysql-data`，挂载到 MySQL `/var/lib/mysql`。

当前 Secret 挂载：

- MySQL 容器挂载 root、app、migrator 三个 Secret。
- Business API 只挂载 app 密码，目标路径为 `/run/secrets/spring.datasource.password`。
- Gateway、Web、AI Service 未挂载数据库 Secret。

### 3.4 MySQL 实际状态

本次只读查询结果：

| 检查项 | 实际结果 |
| --- | --- |
| MySQL 版本 | `8.4.13` |
| 数据库 | `ielts_platform` 存在 |
| 字符集 | `utf8mb4` |
| 排序规则 | `utf8mb4_0900_ai_ci` |
| 全局时区 | `+00:00` |
| `ielts_platform` 表数量 | `0` |
| 业务表 | 无 |
| `flyway_schema_history` | 不存在 |
| root 账号 Host | `localhost`、`127.0.0.1` |
| `root@%` | 不存在 |
| `ielts_app` | `ielts_app@%` |
| `ielts_migrator` | `ielts_migrator@%` |

实际授权：

```text
GRANT USAGE ON *.* TO `ielts_app`@`%`
GRANT SELECT, INSERT, UPDATE, DELETE ON `ielts_platform`.* TO `ielts_app`@`%`

GRANT USAGE ON *.* TO `ielts_migrator`@`%`
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, DROP, REFERENCES, INDEX, ALTER
  ON `ielts_platform`.* TO `ielts_migrator`@`%`
```

没有观察到 `GRANT ALL`、`WITH GRANT OPTION` 或全局用户管理权限。

### 3.5 Secret 和 Git 隔离

- `secrets/mysql_root_password` 存在且非空。
- `secrets/mysql_app_password` 存在且非空。
- `secrets/mysql_migrator_password` 存在且非空。
- 本次未读取或输出三个文件的内容。
- `git check-ignore` 确认以下路径被 `.gitignore` 忽略：
  - `.env`
  - `secrets/mysql_root_password`
  - `secrets/mysql_app_password`
  - `secrets/mysql_migrator_password`

### 3.6 测试和 CI 历史证据

现有已记录执行结果：

- 常规 `pnpm ci:check`：33 个测试通过。
  - Web：2。
  - Gateway：9。
  - Business API：15。
  - Python：7。
- 真实 MySQL DataSource 集成探针：1 个通过。
- 测试记录没有失败和跳过项。

本次未重新执行 `pnpm ci:check`，因此该结果属于历史可追溯证据，不是本次新增执行结果。

当前 GitHub Actions 配置包含四个独立 Job：

- Web
- Java
- Python
- OpenAPI

当前 CI 未覆盖：

- Docker 镜像构建检查。
- MySQL 集成测试。
- 跨服务集成测试。
- Redis。
- Kind/Helm（如纳入 M0）。
- 远端实际运行验证。
- 依赖和镜像安全扫描。
- 构建产物和发布版本规范。

### 3.7 Git 基线

当前仓库：

- 分支：`master`
- 提交：没有任何 commit
- Remote：无
- `git status --short`：所有项目文件仍为未跟踪状态
- GitHub Actions 尚未在远端实际运行

因此 M0-8 中“验证 GitHub Actions 远端 CI”在当前仓库状态下需要后续用户授权首次提交、添加远端并 push；本次不得执行这些操作。

---

## 4. 尚未完成工作

### 4.1 待正式验收的已实施阶段

以下 6 个叶子阶段不应再按“未开发”处理，但也不能自行标记 `VERIFIED` 或 `ACCEPTED`：

| 阶段 | 已完成事实 | 待处理 |
| --- | --- | --- |
| M0-4.1 | 数据库架构、账号边界、Flyway 方向已形成文档 | 统一正式状态；清理过期的 M0-4 阶段拆分和健康检查描述 |
| M0-4.2.1 | 官方 MySQL 8.4 镜像、Digest、架构和元数据已核验 | 统一正式状态；确认后续 Compose 继续固定该 Digest |
| M0-4.2.2 | 初始化 SQL、Secret、账号权限、健康检查设计已实施 | 正式验收；解决文档中未勾选的陈旧验收清单 |
| M0-4.3.1 | Compose 配置、网络、Volume、Secret 和初始化脚本已接入 | 正式验收配置与文档一致性 |
| M0-4.3.2 | MySQL 启动、权限、网络、Volume、重启和链路已实际验证 | 正式验收；确认报告为历史快照不会替代后续 M0-4.4 状态 |
| M0-4.4 | JDBC、HikariCP、Config Tree、数据库 readiness 和故障恢复已验证 | 正式验收；M0-4.6 仍需审计已覆盖项和遗漏项 |

### 4.2 M0-4.5：Flyway 数据库迁移体系

状态：`NOT_STARTED`

目标：

- 引入 Flyway。
- 配置迁移数据库连接。
- 使用 `ielts_migrator`，不使用 root 或 `ielts_app`。
- 建立 `services/java/business-api/src/main/resources/db/migration/`。
- 建立迁移文件命名和版本规范。
- 创建初始迁移或经批准的最小迁移验证方案。
- 验证首次迁移。
- 验证重复启动幂等。
- 验证 `flyway_schema_history` 记录。
- 验证迁移失败处理。
- 建立开发、测试和生产环境迁移流程。

当前差距：

- POM 无 Flyway 依赖。
- 无迁移目录。
- 数据库无 `flyway_schema_history`。
- 当前没有正式业务表设计，因此初始迁移内容是未决决策，不能为了凑 V1 创建无用途业务表。

验收标准：

- Flyway 使用迁移账号成功连接并执行迁移。
- `flyway_schema_history` 由 Flyway 创建和管理。
- 首次迁移成功。
- 重复启动不重复执行。
- 失败的迁移可以被检测和处理。
- 迁移文件版本、命名和审查规则有文档。
- 应用账号不获得 DDL 权限。

### 4.3 M0-4.6：数据库健康检查与故障处理

状态：`NOT_STARTED`

计划验收项：

- 区分 MySQL 容器存活与数据库就绪。
- 数据库 readiness。
- Business API 数据库连接健康状态。
- 数据库暂时不可用时服务行为。
- 数据库恢复后连接恢复。
- 连接池异常处理。
- 初始化失败日志。
- 错误日志不泄露数据库密码。

当前已有部分 M0-4.3 和 M0-4.4 证据：

- MySQL 认证型 healthcheck 已运行。
- Business API liveness/readiness 分离已实现。
- 数据库停止和恢复行为已有报告记录。
- Business API 重启后恢复连接已有报告记录。

注意：这些证据不能直接替代 M0-4.6 的完整验收。M0-4.6 应先复核覆盖范围，只补连接池异常、初始化失败日志、敏感信息保护和正式验收缺口。

### 4.4 M0-4.7：数据库备份与恢复

状态：`NOT_STARTED`

计划验收项：

- 设计备份方案。
- 确定备份存储位置。
- 确定命名规范。
- 确定保留策略。
- 实施备份脚本。
- 实施恢复流程。
- 验证备份文件有效性。
- 验证恢复成功。
- 验证恢复后数据完整性。
- 编写备份与恢复文档。

当前差距：

- 无备份脚本。
- 无备份目录规范。
- 无恢复演练记录。
- 无保留策略。

未来恢复测试具有数据风险，必须在隔离测试数据、受保护备份和用户明确授权的前提下执行，不得直接覆盖当前 MySQL 数据。

### 4.5 M0-5：Redis 接入与缓存基础设施

状态：`NOT_STARTED`

计划验收项：

- 评估 Redis 使用场景。
- 确认 Redis 版本和镜像来源。
- 设计网络边界。
- 设计持久化策略。
- 设计密码和 Secret 管理。
- 接入 Docker Compose。
- 配置健康检查。
- Java 服务引入必要客户端。
- 建立 Key 命名规范。
- 建立 TTL 和失效策略。
- 设计穿透、击穿、雪崩防护。
- 验证 Redis 不可用时的降级行为。

当前差距：

- Compose 无 Redis 服务。
- 无 Redis 容器、网络、Volume 或 Secret。
- 尚无明确使用场景和版本决策。
- 当前 `.env.example` 只有 Redis 占位变量，不等于已实施配置。

### 4.6 M0-6：统一配置与密钥管理

状态：`NOT_STARTED`

计划验收项：

- 分离 development、test、production。
- 统一配置命名规范。
- 完善 `.env.example`。
- 建立环境变量校验。
- 统一数据库密码管理。
- 设计 AI Provider API Key 管理。
- 设计内部服务认证配置。
- 建立 Secret 管理规范。
- 检查 Git 忽略规则。
- 防止日志输出敏感信息。
- 建立生产配置检查清单。
- 验证配置缺失时清晰报错。

当前差距：

- 配置分散在 `compose.yaml`、Java `application.yml`、`.env.example` 和本地 Secret。
- `.env.example` 中 `MYSQL_HOST` 等变量并非当前 Java 配置的直接消费项。
- 数据库 Secret 已挂载，但统一配置边界、命名和环境校验尚未完成。
- Redis 变量尚无可对应的实际服务。

### 4.7 M0-7：日志、追踪与监控

状态：`NOT_STARTED`

计划验收项：

- 统一 Request ID 和 Trace ID。
- 统一日志字段。
- 统一异常日志结构。
- 关联 Web、Gateway、Business API 的日志。
- 关联 Business API 与 AI Service 的调用日志边界。
- 服务健康监控。
- API 耗时监控。
- 错误率监控。
- 数据库连接池监控。
- Redis 监控。
- OpenTelemetry 规划。
- 日志保留和清理策略。

当前差距：

- Gateway、Business API 和 AI Service 已有部分 Request/Trace ID 基础。
- 尚无统一日志格式、采集链路、指标后端和监控验收。
- Business API 与 AI Service 目前没有实际业务调用，因此对应日志关联的实现边界待决策。

### 4.8 M0-8：自动化测试与 CI/CD 完善

状态：`NOT_STARTED`

计划验收项：

- 完善 Web 单元测试和组件测试。
- 完善 Java 单元测试和集成测试。
- 完善 Python 单元测试和 API 测试。
- 建立数据库集成测试。
- 建立跨服务集成测试。
- 建立 Docker 镜像构建检查。
- 验证 GitHub Actions 远端 CI。
- 建立代码质量门禁。
- 建立依赖安全检查。
- 建立构建产物管理。
- 建立发布版本规范。

当前差距：

- CI 只覆盖 Web、Java、Python、OpenAPI 四项。
- 无镜像构建 Job。
- 无数据库和跨服务集成 Job。
- 无远端执行证据。
- 无正式发布版本和产物流程。
- 当前应用镜像仍使用 `m0-3.2` 标签，即使 Business API 已加入 M0-4.4 的 JDBC 功能；版本规范应在 M0-8 统一处理。

---

## 5. M0 架构依赖图

### 5.1 主依赖关系

```mermaid
flowchart TD
    M01[M0-1 架构基线] --> M02[M0-2 工程初始化]
    M02 --> M031[M0-3.1 容器化设计]
    M031 --> M032[M0-3.2 Dockerfile 与镜像]
    M032 --> M033[M0-3.3 Compose 与网络]

    M033 --> M041[M0-4.1 数据库设计]
    M041 --> M0421[M0-4.2.1 MySQL 镜像核验]
    M0421 --> M0422[M0-4.2.2 MySQL 初始化设计]
    M0422 --> M0431[M0-4.3.1 Compose 配置接入]
    M0431 --> M0432[M0-4.3.2 MySQL 运行时验证]
    M0432 --> M044[M0-4.4 JDBC 接入]
    M044 --> M045[M0-4.5 Flyway]
    M045 --> M046[M0-4.6 数据库健康与故障]
    M045 --> M047[M0-4.7 备份与恢复]

    M033 --> M05[M0-5 Redis]
    M044 --> M06[M0-6 配置与密钥]
    M05 --> M06

    M045 --> M07[M0-7 日志追踪监控]
    M046 --> M07
    M047 --> M07
    M05 --> M07
    M06 --> M07

    M07 --> M08[M0-8 测试与 CI/CD]
    M08 --> FINAL[M0 综合验收]

    M07 -. 若确认纳入 M0 .-> K8S[Kind + 最小 Helm]
    K8S -. 必须位于最终 CI 验收前 .-> M08
```

### 5.2 必须顺序执行的主链

```text
M0-1
 -> M0-2
 -> M0-3.1
 -> M0-3.2
 -> M0-3.3
 -> M0-4.1
 -> M0-4.2.1
 -> M0-4.2.2
 -> M0-4.3.1
 -> M0-4.3.2
 -> M0-4.4
 -> M0-4.5
 -> M0-4.6
 -> M0-4.7
```

M0-4.6 和 M0-4.7 在逻辑上都依赖 M0-4.5；当前建议仍按 M0-4.5 → M0-4.6 → M0-4.7 连续执行，以减少数据库状态切换和重复测试。

### 5.3 可并行或可合并执行的工作

- M0-5 在 M0-3.3 完成后具备独立规划条件，可与 M0-4 后续设计并行，但不应在数据库运行时验收未稳定时同时修改 Compose。
- M0-4.7 的备份设计与 M0-5 的 Redis 持久化设计可以并行评审，但实际资源变更仍建议串行执行。
- M0-6 可在 M0-4.4 和 M0-5 方案明确后集中收口，不适合在变量和组件尚未稳定前反复重写。
- M0-4.6 应复用 M0-4.3/4.4 已有证据，只补缺口。
- M0-8 的测试扩展和远端 CI 必须最后实施。
- 若确认 Kind/Helm 属于 M0，应作为独立条件阶段插入 M0-7 之后、M0-8 远端 CI 验证之前，不能隐藏在 M0-8 中。

---

## 6. M0 最终验收标准

### 6.1 无争议的汇总验收标准

以下标准来自 `docs/milestones/README.md`、`docs/11-ROADMAP.md`、ADR 和现有阶段文档，未新增产品需求：

| 类别 | 最终验收要求 | 依据 |
| --- | --- | --- |
| 工程质量 | Web、Gateway、Business API、AI Service 均可安装、构建和测试 | M0-2、总路线图 |
| 容器化 | 四个应用镜像可构建；Compose 可启动必要依赖 | M0-3、M0-8 |
| 最小链路 | Browser → Gateway → Business API `/api/v1/health` 可访问 | ADR-0001、M0-3 |
| AI 独立运行 | AI Service liveness/readiness 正常；不直接访问核心 MySQL；不暴露公网业务路由 | ADR-0002、M0-3 |
| 数据库 | MySQL 固定版本；初始化、字符集、权限、网络隔离、持久化通过 | M0-4.1-M0-4.4 |
| 迁移 | Flyway 可首次迁移、重复启动幂等、历史记录正确、失败可诊断 | M0-4.5 |
| 数据库韧性 | liveness/readiness 区分、数据库故障与恢复、连接池处理、日志不泄密 | M0-4.6 |
| 备份恢复 | 备份可生成、可验证、可恢复，恢复后数据完整 | M0-4.7 |
| Redis | 使用场景、网络、持久化、Secret、健康检查、客户端和降级行为可验收 | M0-5 |
| 配置与 Secret | 环境分离；真实密码不进 Git；缺配置清晰报错；日志不泄露敏感信息 | M0-6 |
| 可观测性 | Request ID/Trace ID 可关联服务日志；健康、耗时、错误率、DB 和 Redis 有监控方案 | M0-7 |
| 测试与 CI | 单元、集成、数据库和跨服务测试可重复运行；镜像构建检查进入 CI；远端 CI 可执行并阻断失败 | M0-8 |
| 文档 | README、开发环境文档、阶段文档与实际实现一致 | M0 总体要求 |

### 6.2 条件性验收标准

以下内容在现有资料中存在范围冲突，必须经用户/架构审核决定后才能写入最终 M0 验收：

- Kind 集群是否可以启动最小服务。
- 最小 Helm Chart 是否属于 M0 交付物。
- 是否要求在远端 GitHub Actions 中实际运行 PR CI。
- 是否要求在 M0 中执行浏览器自动化测试。

### 6.3 不建议作为 M0 验收标准的内容

- 用户注册、登录、JWT、RBAC。
- 正式 IELTS 业务表和完整学习流程。
- 真实 AI Provider 和 AI 评分。
- RocketMQ、Outbox、AI Worker。
- 生产 ACK/ACR/RDS、生产 TLS、生产 Secret Manager。
- 跨生产环境压测、灾备和商业化功能。

---

## 7. M0 范围之外的工作

| 后续阶段 | 明确不在当前 M0 提前实施的内容 | 依据 |
| --- | --- | --- |
| M1 | 注册登录、JWT、用户资料、RBAC、Tenant、订阅、额度、OSS、管理后台 | `docs/milestones/README.md` M1 |
| M2 | IELTS 听力、阅读、写作、口语、题库、词汇与完整学习业务 | M2 规划 |
| M3 | 真实 AI Provider、写作批改、Prompt/结构化报告、Outbox、RocketMQ、AI Worker | M3 规划、ADR-0002 |
| M4 | 口语、转写、RAG、Agent、AI 导师及受控工具调用 | M4 规划 |
| M5 | Ubuntu/生产部署、生产 CI/CD、ACK/ACR/RDS、OSS、TLS、Secret Manager、生产监控 | M5 规划、`docs/08-ALIYUN-DEPLOYMENT.md` |

### 7.1 M0 内部仍需区分的内容

- Redis 是 M0-5，不属于后续 M5；但 Redis 的具体业务使用场景和版本尚未批准。
- MySQL 是 M0-4 的核心基础设施，但正式业务表设计不属于当前已批准 M0 内容。
- AI Service 在 M0 只有健康检查；Java → AI 内部业务调用不属于 M0。
- 配置管理可以预留 AI Provider Key 的规范，但不得在 M0 接入真实 Provider。
- 可观测性规划属于 M0-7，但生产级监控平台、告警值班和商业化 SLI/SLO 不属于当前已验证范围。

---

## 8. 架构冲突与未决决策

### 8.1 文档冲突

| 编号 | 严重性 | 冲突内容 | 影响 | 处理要求 |
| --- | --- | --- | --- | --- |
| C1 | 需决策 | `docs/11-ROADMAP.md` 和 ADR-0001 要求 M0 建立 Kind 与最小 Helm，并验证 Kind 可部署；`docs/milestones/README.md` 的 M0-1-M0-8 详细阶段没有 Kind/Helm 子阶段；根 README、`docs/07-DEV-ENVIRONMENT.md` 和当前实现将 Kind/Helm 标为尚未实施 | 决定 M0 最终验收是否必须包含本地 Kubernetes 和 Helm | 用户必须决定：纳入 M0，或明确视为后续基础设施阶段；不得自行隐藏 |
| C2 | 需决策 | `docs/11-ROADMAP.md` 对 M0 的总体定义偏“工程骨架与最小部署链路”；`docs/milestones/README.md` 还包含 Redis、统一配置、监控和完整 CI/CD 完善 | 影响 Master Prompt 的最终范围和总工期 | 以详细 README 为主时，必须补充 Kind/Helm 裁决；不能只说“按 README”而忽略路线图冲突 |
| C3 | 高 | 详细里程碑有各阶段验收，但没有统一的 M0 Final Acceptance 节点或报告文件 | 容易将各阶段 `IMPLEMENTED` 误当成 M0 完成 | Master Prompt 应新增一个“汇总验收执行阶段”，但仍不得自行标 `ACCEPTED` |
| C4 | 中 | 允许状态体系为 `NOT_STARTED / IN_PROGRESS / BLOCKED / IMPLEMENTED / VERIFIED / ACCEPTED`，但 M0-4.1、M0-4.2.1 使用“已完成，待最终验收确认”等非标准文本 | 状态无法机械化判断 | 后续文档修订时统一为合法状态；本次仅报告，不修改 |
| C5 | 中 | `M0-4.1-database-foundation.md` 仍使用旧的 M0-4.2-M0-4.6 拆分：容器、Volume、JDBC+Flyway、事务、最终验收 | 与当前 M0-4.2.1、4.2.2、4.3.1、4.3.2、4.4-4.7 不一致 | 以当前详细 README 和实际实施文档为准，但必须记录旧文档为历史设计 |
| C6 | 中 | `M0-4.1-database-foundation.md` 仍含 `mysqladmin ping` 健康检查描述；当前 M0-4.2.2 和 Compose 使用认证型 `SELECT 1` | 可能导致后续实施重复采用弱健康检查 | 后续统一采用已审核的 `SELECT 1` 方案，不修改历史文档 |
| C7 | 中 | `M0-4.2.2-mysql-initialization.md` 第 14 节仍有未勾选验收项，但第 17 节和 M0-4.3 报告已记录运行时完成 | 文档状态自相矛盾 | 后续总执行计划必须基于实际运行证据和最新记录，不能把旧复选框当作失败证据 |
| C8 | 低 | M0-4.3 验收报告仍写“Business API 尚未实现 JDBC”，该描述在 M0-4.4 完成后已过期 | 历史报告与当前实现冲突 | 保留为历史快照，Master Prompt 中引用时必须注明时间点 |
| C9 | 需决策 | `M0-7` 要求关联 Business API 与 AI Service 的调用日志；ADR-0002 明确 M0 不实现内部 AI 业务 API | 是否要为日志关联新增 M0 调用链，还是只记录健康检查/未来预留 | 用户/架构决定 M0-7 的实现边界 |
| C10 | 中 | `docs/03-ARCHITECTURE.md` 前端技术栈列出 Pinia 和 Vue Router；Web 实际只依赖 Vue/Vite/TypeScript | 可能把未来技术基线误当成 M0 验收项 | 明确它们是后续前端功能依赖还是 M0 基础依赖 |
| C11 | 需决策 | M0-8 要求远端 GitHub Actions 验证，但仓库无 commit、无 remote | 无法在当前状态下执行远端验证 | 需要用户授权首次 Git 提交、添加 remote 和 push；本次禁止执行 |
| C12 | 中 | M0-4.5 要建立初始迁移，但 M0-4.1 又明确不能为凑 V1 创建无意义业务表 | 初始迁移内容未决 | 决定采用何种最小迁移验证方式；不得擅自创建正式业务表 |
| C13 | 中 | `.env.example` 有 `REDIS_HOST=localhost`，未来 Compose 内部应使用服务名 | 容易产生主机/容器配置混用 | M0-5/M0-6 明确 Compose 服务名和宿主开发覆盖规则 |
| C14 | 中 | 当前 `.env.example` 的 `MYSQL_HOST`、`MYSQL_USERNAME` 等不是当前 Java `application.yml` 的直接变量；JDBC URL 在配置中固定 | 示例配置与实际消费不一致 | M0-6 统一配置来源和变量映射 |
| C15 | 低 | 应用镜像仍统一使用 `m0-3.2` 标签，但 Business API 已有 M0-4.4 JDBC 功能 | 镜像版本与实际功能不一致 | 由 M0-8 建立版本和构建产物规范 |

### 8.2 尚未确定的技术决策

1. **Kind/Helm 是否属于 M0**：这是当前最大的范围阻塞项。
2. **M0-4.5 初始迁移内容**：是创建最小无业务表迁移、使用 baseline，还是仅验证 Flyway 历史表能力。
3. **M0-4.6 的正式边界**：是否将 M0-4.4 已完成的数据库 readiness 和恢复测试直接作为阶段证据，还是逐项重新验收。
4. **M0-4.7 的恢复目标环境**：恢复测试在现有 `ielts_platform`、临时数据库还是隔离实例上进行。
5. **Redis 版本、镜像来源和具体使用场景**：当前未批准任何具体 Redis 用途。
6. **Redis 客户端归属**：Business API、Gateway 或未来服务各自是否需要客户端，必须按使用场景决定。
7. **M0-6 的 AI Provider Key 管理范围**：只建立占位规范和检查，还是预留真实 Provider 配置结构。
8. **M0-7 的监控后端**：OpenTelemetry + Prometheus/Grafana/Loki 或阿里云托管方案尚未定案。
9. **M0-7 的 Java 与 Python 日志关联**：ADR-0002 与阶段任务存在范围差异。
10. **M0-8 的依赖安全扫描和构建产物工具**：尚未确定。
11. **远端 CI 的仓库托管地址和分支策略**：当前无 remote，无法验证。
12. **Pinia 和 Vue Router 是否进入 M0**：当前详细 M0 没有对应任务，架构文档有技术栈描述。

---

## 9. 重复工作和测试优化建议

### 9.1 不重复实施的内容

- 不重新实施 M0-1、M0-2、M0-3.1、M0-3.2、M0-3.3。
- 不重新创建已运行的 MySQL 容器、Named Volume、`data-network` 或 Secret 文件。
- 不重新验证已成事实的 MySQL Digest，除非发生镜像引用变更。
- 不重新引入 JDBC 或改回 JPA/Hibernate。
- 不重新设计已经验证的 `ielts_app` DML 和 `ielts_migrator` schema 权限，除非迁移实际要求改变。

### 9.2 可以连续执行的阶段

| 连续执行组 | 原因 | 建议 |
| --- | --- | --- |
| M0-4.5 → M0-4.6 | 都依赖 MySQL、JDBC 和迁移历史 | 数据库配置变更集中完成，减少容器重启次数 |
| M0-4.6 → M0-4.7 | 故障处理和备份恢复都涉及数据库状态 | 在同一基础设施稳定窗口内执行，但恢复测试需单独数据保护 |
| M0-5 → M0-6 | Redis 引入会带来新的配置、Secret 和网络变量 | 先确定 Redis 方案，再统一配置收口 |
| M0-6 → M0-7 | 配置、日志字段和监控环境必须一致 | 先统一配置，再验证日志和指标 |
| M0-7 → M0-8 | M0-8 必须验证最终技术栈和观测能力 | 先稳定运行配置，再扩展 CI 和集成测试 |
| 条件性 Kind/Helm → M0-8 | Kind/Helm 是构建与部署验证的一部分 | 只有用户确认纳入 M0 后才插入 |

### 9.3 测试合并策略

- M0-4.5 阶段重点执行 Flyway 首次迁移、重复启动、历史表和失败路径测试。
- M0-4.6 不重复全部 JDBC 测试，只补连接池异常、日志安全和正式 readiness 验收。
- M0-4.7 的备份恢复测试必须保留独立证据，不能被普通容器重启测试替代。
- M0-5 的 Redis 测试应覆盖连接、TTL、Secret、故障降级和网络边界。
- M0-6 和 M0-7 可合并执行一次敏感信息日志扫描和配置缺失测试。
- M0-8 统一执行跨服务集成、镜像构建和远端 CI 验证。
- `pnpm ci:check` 不需要在每个文档步骤重复运行；建议在以下门禁执行：
  1. 基线审计完成时。
  2. M0-4 数据库与 Java 变更完成后。
  3. Redis 和配置变更完成后。
  4. 最终 M0 综合验收前。

### 9.4 必须保留的验收

- 真实数据库迁移前的备份。
- 迁移失败后的真实错误记录。
- Secret 不泄露的验证。
- 应用账号 DML 与 DDL 拒绝验证。
- 迁移账号 DDL 与用户管理拒绝验证。
- data-network 和内部网络隔离验证。
- Volume 持久化和恢复验证。
- Web → Gateway → Business API 真实 HTTP 链路。
- AI Service 独立 liveness/readiness。
- Docker 镜像构建检查。
- 远端 GitHub Actions 实际运行结果（若范围确认）。
- Kind 中部署访问（若范围确认）。

---

## 10. M0 Master Prompt 执行建议

### 10.1 推荐总体顺序

```text
P0 只读基线审计与状态归并
 -> P1 用户裁决范围冲突和未决技术决策
 -> P2 M0-4.5 Flyway
 -> P3 M0-4.6 数据库健康与故障处理
 -> P4 M0-4.7 数据库备份与恢复
 -> P5 M0-5 Redis
 -> P6 M0-6 统一配置与密钥管理
 -> P7 M0-7 日志、追踪与监控
 -> P8 条件性 Kind + 最小 Helm（仅在用户确认纳入 M0 时）
 -> P9 M0-8 自动化测试与 CI/CD
 -> P10 M0 综合验收与唯一总报告
```

### 10.2 每个阶段的统一执行协议

每个阶段必须按以下顺序执行：

1. 读取该阶段文档、相关 ADR、当前代码和配置。
2. 对照实际实现列出已完成项、缺口和风险。
3. 只实施该阶段范围内的变更。
4. 先运行影响范围内的静态检查和单元测试。
5. 再运行该阶段必需的运行时验收。
6. 失败时自动诊断和修复；不得删除 Volume、重置数据库、关闭测试或弱化断言。
7. 阶段完成后记录真实命令、退出码、测试结果、文件影响和未验证项。
8. 阶段状态最多推进到 `IMPLEMENTED`；`VERIFIED` 和 `ACCEPTED` 由 ChatGPT 和用户决定。
9. 不因非阻塞问题无意义停下；只有安全、数据、Secret、权限、范围或不可恢复环境问题才停止。

### 10.3 必须等待用户确认的高风险操作

- Git 首次提交、添加 remote、push。
- 删除或重置数据库。
- 删除 Docker Volume。
- 执行 `docker compose down -v`。
- 进行可能覆盖现有数据的恢复演练。
- 引入 Kind/Helm 或其他未批准基础设施。
- 修改已经确认的技术选型或账号权限模型。

### 10.4 测试门禁建议

| 门禁 | 必需测试 |
| --- | --- |
| M0-4.5 | Flyway 依赖、迁移连接、首次迁移、重复启动、失败路径、历史表 |
| M0-4.6 | liveness/readiness、数据库故障/恢复、连接池、日志敏感信息 |
| M0-4.7 | 备份、校验、恢复、完整性、保留策略 |
| M0-5 | Redis 连接、健康检查、网络、Secret、TTL、降级 |
| M0-6 | 环境分离、配置校验、缺配置报错、敏感日志扫描 |
| M0-7 | Request/Trace ID 关联、健康/耗时/错误率/DB/Redis 观测 |
| M0-8 | 单元、集成、数据库、跨服务、镜像构建、远端 CI、质量门禁 |
| M0 Final | 真实 HTTP 链路、五/六服务状态、网络、Volume、文档和全量回归 |

### 10.5 总执行计划的推荐合并方式

建议在 Master Prompt 中把任务分成以下连续执行块：

1. **数据库收口块**：M0-4.5 + M0-4.6 + M0-4.7。
2. **缓存与配置块**：M0-5 + M0-6。
3. **可观测性与部署能力块**：M0-7，以及经用户确认后的 Kind/Helm。
4. **质量门禁块**：M0-8。
5. **M0 综合验收块**：全量回归、证据归档和最终报告。

每个块内部自动连续完成，不需要每个子阶段后等待用户；只在上述高风险操作或范围决策处请求确认。

### 10.6 最终总报告建议

建议最终生成一份统一的 M0 总验收报告，至少包含：

- M0 各顶层阶段和叶子阶段状态。
- 已实施、已验证、待验收和未完成项。
- 所有命令和退出码。
- 所有静态检查、单元、集成、运行时和 CI 证据。
- Docker 容器、网络、Volume、端口和 Secret 状态。
- 数据库迁移、权限、备份恢复证据。
- 文档冲突和遗留决策。
- Git 工作区影响。
- M0 是否建议标记为 `IMPLEMENTED`。
- `VERIFIED`/`ACCEPTED` 仅作为用户和 ChatGPT 的审核建议，不由执行代理自行写入。

---

## 11. 审计影响与未验证事项

### 11.1 本次文件影响

- 本次仅创建 `docs/milestones/M0-master-plan-audit.md`。
- 未修改 `compose.yaml`。
- 未修改 Dockerfile。
- 未修改 Java、Python、Web 源码。
- 未修改 POM、依赖、`application.yml` 或 `.env.example`。
- 未修改 Secret。
- 未修改现有里程碑状态。

### 11.2 本次环境影响

- 未创建、删除、启动或停止容器。
- 未创建、删除或修改 Docker Network。
- 未创建、删除或修改 Docker Volume。
- 未执行 Flyway。
- 未创建、修改或删除数据库表和数据。
- 仅执行了 MySQL 只读查询和 Docker 只读检查。

### 11.3 尚未验证的事项

- 本次未重新运行 `pnpm ci:check`。
- 本次未重新执行完整账号权限测试。
- 本次未执行数据库故障、备份或恢复测试。
- 本次未验证远端 GitHub Actions。
- 本次未执行 Kind 或 Helm。
- 本次未验证 M0-4.5 以后任何尚未开始阶段的功能。

### 11.4 审计结论

当前实际状态与“M0-4.5 尚未开始”的已知基线一致：

- M0 共 8 个顶层阶段、18 个可执行叶子阶段。
- 5 个叶子阶段正式 `ACCEPTED`。
- 6 个叶子阶段已实施，等待最终验收。
- 7 个叶子阶段尚未开始。
- 当前下一阶段是 M0-4.5。
- M0 尚未完成，不能标记为完成或 `ACCEPTED`。
- 进入 M0-4.5 前，最关键的范围问题是 Kind/Helm 是否属于 M0；进入 M0-4.5 实施前，最关键的技术决策是初始迁移内容。