# AI IELTS Learning Platform

[![CI](https://github.com/jiangjiayin2001/ielts-platform/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/jiangjiayin2001/ielts-platform/actions/workflows/ci.yml)

面向个人学习者、教师与培训机构的多租户 AI IELTS 学习平台。

当前版本处于 **M0 工程底座收尾阶段（M0-4.5～M0-8 已实施，待正式验收）**。Web、Gateway、Business API、AI Service、MySQL、Redis 与一次性 `db-migrate` Job 已可通过 Docker Compose 运行；Flyway 迁移管线、Redis 基础设施、结构化日志/Prometheus 与 Kind + Helm 本地部署验证均已落地。登录、IELTS 业务、消息队列和真实 AI 调用尚未实现。

## 分支与环境

| 分支 | 用途 |
|---|---|
| `main` | 生产分支，只接受 `release/*` 与 `hotfix/*`，打 `vX.Y.Z` 标签发布 |
| `develop` | 默认分支，日常集成，所有 `feature/*` 合入这里 |
| `feature/<task-id>` | 单个开发任务 |
| `release/vX.Y.Z` | 发布验收分支，只修 bug |
| `hotfix/<task-id>` | 线上紧急修复 |

环境对应：本地开发 → `test`（预发）→ `production`。分支保护、发布流程、环境配置详见 `docs/13-BRANCHING-AND-ENVIRONMENTS.md`。

新克隆仓库后先执行一次：

```powershell
.\scripts\dev\setup-git.ps1
```

它会启用 `pre-push` 钩子，阻止直接推送 `main` / `develop`（GitHub Free 私有仓库不支持服务端保护）。

## 当前工程

| 工程 | 目录 | 技术栈 | 本地端口 | 职责 |
|---|---|---|---:|---|
| Web | `apps/web` | Vue 3 + TypeScript + Vite | 5173 | 前端页面与 `/api` 开发代理 |
| Business API | `services/java/business-api` | Spring Boot 4.2 Servlet | 8081 | Java 业务单体骨架与健康检查 |
| API Gateway | `services/java/api-gateway` | Spring Cloud Gateway 5.1 WebFlux | 8080 | 边缘路由与 Request ID |
| AI Service | `services/ai-service` | Python 3.12 + FastAPI | 8000 | 独立 AI 服务骨架与健康检查 |
| MySQL | `infra/mysql` | MySQL 8.4 + Docker named volume | 3306（内部） | Business API 核心数据库 |
| Redis | `infra/redis` | Redis 8.2.12 + Docker named volume | 6379（内部） | 缓存基础设施与 Secret 验证 |
| db-migrate | `services/java/business-api` | Spring Boot Flyway profile | — | 一次性数据库迁移 Job |

当前调用关系：

```text
Browser / Web :5173
  -> API Gateway :8080
  -> Business API :8081
  -> MySQL :3306（data-network）
  -> Redis :6379（cache-network）

db-migrate Job -> MySQL（一次性 Flyway 迁移）
AI Service :8000 独立运行（ai-network）
```

重要边界：

- Gateway 当前只将 `/api/**` 转发到 Business API。
- Business API 是核心 MySQL 的唯一业务访问入口。
- Gateway、Web 和 AI Service 不能直接访问 MySQL。
- AI Service 尚未接入 Gateway，也尚未被 Java Business API 调用。
- Business API 已接入 Spring JDBC、MySQL Connector/J 和 HikariCP。
- Flyway 迁移管线与 Redis 缓存基础设施已实施，正式业务表尚未创建。
- RocketMQ、Outbox 和 AI Worker 尚未实施。
- Docker Compose 已用于七个服务；Kind + Helm 本地部署链路已跑通，ACK 生产部署尚未实施。
- GitHub Actions 工作流已创建，但尚未在 GitHub 远端实际运行验证。
- 当前没有完整 IELTS 业务功能，不应把本阶段描述为已完成产品。

## 目录结构

```text
ielts-platform/
├── apps/
│   └── web/                         # Vue 3 Web
├── services/
│   ├── java/
│   │   ├── pom.xml                  # Maven 聚合工程
│   │   ├── api-gateway/             # Spring Cloud Gateway
│   │   └── business-api/            # Spring Boot Business API
│   └── ai-service/                  # FastAPI AI Service
├── contracts/
│   └── openapi/platform.yaml        # 最小公开 API 契约
├── scripts/
│   └── ci-check.mjs                 # 本地全项目检查脚本
├── .github/workflows/ci.yml         # GitHub Actions
├── docs/                            # 产品、架构、安全和部署文档
├── package.json                     # pnpm Workspace 根配置
├── pnpm-workspace.yaml
├── pnpm-lock.yaml
├── .tool-versions
└── .env.example
```

## 固定工具版本

| 工具 | 版本 |
|---|---:|
| Node.js | 24.19.0 |
| pnpm | 11.25.0 |
| JDK | 21.0.4 |
| Maven Wrapper | 3.9.4 |
| Spring Boot | 4.2.0 |
| Spring Cloud | 2026.0.0 |
| Spring Cloud Gateway | 5.1.0 |
| Python | 3.12.16 |
| uv | 0.13.12 |
| Vue | 3.5.47 |
| Vite | 8.4.1 |
| TypeScript | 6.0.3 |
| FastAPI | 0.165.1 |

版本以 `.tool-versions`、`package.json`、`services/java/pom.xml`、`services/ai-service/pyproject.toml` 和对应锁文件为准。

## 安装步骤

### 1. 安装并验证 Node.js

项目要求 Node.js `24.19.0`。请从 Node.js 官方下载页面安装对应版本：

- https://nodejs.org/en/download

安装后重新打开 PowerShell 并验证：

```powershell
node --version
```

预期：

```text
v24.19.0
```

Corepack 是 Node.js 附带的包管理器启动器，不是 Node.js 的安装命令。使用 Corepack 启用并准备项目固定的 pnpm：

```powershell
corepack enable
corepack prepare pnpm@11.25.0 --activate
pnpm --version
```

预期：

```text
11.25.0
```

### 2. 安装并验证 JDK 21.0.4

项目要求 JDK `21.0.4`。推荐使用 Eclipse Temurin：

- https://adoptium.net/temurin/releases/

安装后重新打开 PowerShell，验证：

```powershell
java -version
javac -version
```

预期 Java 版本为 `21.0.4`。

如果 `java` 版本不正确，在 Windows 中设置：

```powershell
$env:JAVA_HOME = "<Temurin JDK 21.0.4 安装目录>"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -version
```

需要永久生效时，可通过 Windows“系统环境变量”设置用户级 `JAVA_HOME`，并将 `%JAVA_HOME%\bin` 加入用户 PATH。

项目已包含 Maven Wrapper，不需要额外安装全局 Maven：

- Windows：`services\java\mvnw.cmd`
- Linux/macOS：`services/java/mvnw`
- Wrapper 使用项目固定的 Maven `3.9.4`

Windows 验证：

```powershell
.\services\java\mvnw.cmd -version
```

预期：

```text
Apache Maven 3.9.4
Java version: 21.0.4
```

### 3. 安装并验证 uv 0.13.12

使用 Astral 官方 Windows PowerShell 安装命令：

```powershell
powershell -ExecutionPolicy Bypass -c "irm https://astral.sh/uv/0.13.12/install.ps1 | iex"
```

安装完成后重新打开 PowerShell，并验证：

```powershell
uv --version
```

预期：

```text
uv 0.13.12
```

如果 `uv` 找不到，先定位实际安装位置。当前项目的官方安装脚本示例位置是 `$HOME\.local\bin`，但不要假定所有安装方式都使用这个目录：

```powershell
$uvCommand = Get-Command uv -ErrorAction SilentlyContinue

if ($uvCommand) {
  $uvDir = Split-Path $uvCommand.Source -Parent
  $env:Path = "$uvDir;$env:Path"
} elseif (Test-Path "$HOME\.local\bin\uv.exe") {
  $uvDir = "$HOME\.local\bin"
  $env:Path = "$uvDir;$env:Path"
} else {
  Write-Error "请先找到 uv.exe 的实际安装目录"
}

uv --version
```

上述 PATH 修改仅对当前 PowerShell 会话生效。需要永久加入 Windows 用户 PATH 时：

```powershell
$currentUserPath = [Environment]::GetEnvironmentVariable("Path", "User")
$pathEntries = @($currentUserPath -split ";" | Where-Object { $_ })

if ($pathEntries -notcontains $uvDir) {
  $pathEntries += $uvDir
}

[Environment]::SetEnvironmentVariable("Path", ($pathEntries -join ";"), "User")
```

之后重新打开 PowerShell，再次用 `uv --version` 验证。

确认 uv 后安装项目指定 Python：

```powershell
uv python install 3.12.16
uv python find 3.12.16
```

不要使用系统 Python 3.9 替代。

### 4. 安装锁定依赖

```powershell
pnpm install --frozen-lockfile

Push-Location .\services\ai-service
uv sync --locked
Pop-Location
```

要求：

- 不删除或重新生成 `pnpm-lock.yaml` 来绕过依赖问题。
- 不删除或重新生成 `uv.lock` 来绕过依赖问题。
- 不手动升级固定版本。

## 启动服务

集成本地环境使用 Docker Compose。首次启动前确认 `secrets/` 下四个 Secret 文件存在（三个数据库密码与一个 Redis 密码），并执行预检查：

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\check-mysql-secrets.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\check-runtime-secrets.ps1
docker compose config
docker compose up -d --wait
docker compose ps
```

启动顺序由 Compose 依赖管理：

1. MySQL、Redis healthy。
2. `db-migrate` Job 成功完成 Flyway 迁移。
3. Business API healthy，readiness 包含数据库 `SELECT 1`。
4. API Gateway healthy。
5. Web healthy。
6. AI Service 独立 healthy。

只有 Web 发布宿主机端口：

```text
http://localhost:5173
```

Business API 的默认配置依赖 Compose 服务名 `mysql` 和 `/run/secrets/spring.datasource.password`，不要使用默认配置直接在宿主机启动 Business API。

停止服务：

```powershell
docker compose stop
```

禁止执行 `docker compose down -v`，该命令会删除 MySQL Volume 和本地数据。

## 服务端口

| 服务 | 地址 | 宿主机访问 |
|---|---|---|
| Web / Nginx | `http://localhost:5173` | 是 |
| API Gateway | `api-gateway:8080` | 否 |
| Business API | `business-api:8081` | 否 |
| MySQL | `mysql:3306` | 否 |
| Redis | `redis:6379` | 否 |
| AI Service | `ai-service:8000` | 否 |

## 健康检查

### 容器状态

```powershell
docker compose ps
```

预期五个容器均为 `healthy`。

### Business API

```powershell
docker compose exec -T business-api wget -qO- http://127.0.0.1:8081/actuator/health/liveness
docker compose exec -T business-api wget -qO- http://127.0.0.1:8081/actuator/health/readiness
```

预期：

```text
Liveness: {"status":"UP"}
Readiness: {"status":"UP"}，包含数据库 SELECT 1
```

### API Gateway

```powershell
docker compose exec -T api-gateway wget -qO- http://127.0.0.1:8080/actuator/health/liveness
docker compose exec -T api-gateway wget -qO- http://127.0.0.1:8080/actuator/health/readiness
```

### AI Service

```powershell
docker compose exec -T ai-service python -c "import urllib.request; print(urllib.request.urlopen('http://127.0.0.1:8000/health/liveness', timeout=2).read().decode())"
docker compose exec -T ai-service python -c "import urllib.request; print(urllib.request.urlopen('http://127.0.0.1:8000/health/readiness', timeout=2).read().decode())"
```

### Web → Gateway → Business API

```powershell
$response = Invoke-WebRequest `
  http://localhost:5173/api/v1/health `
  -Headers @{"X-Request-Id"="web-chain-123"}

$response.StatusCode
$response.Headers["X-Request-Id"]
($response.Content | ConvertFrom-Json).meta.traceId
```

预期：

```text
200
web-chain-123
web-chain-123
```

### Request ID

所有服务接受 `X-Request-Id`：

- 合法值原样保留。
- 缺失时生成 UUID。
- 非法时生成新 UUID。
- 最终 ID 通过响应 Header 返回。

当前仅实现请求关联，不是完整的 W3C Distributed Tracing。

## 完整本地检查

```powershell
pnpm ci:check
```

该命令依次执行：

1. Web 类型检查、ESLint、Prettier、Vitest 和生产构建。
2. Java Maven Wrapper 多模块验证。
3. Python Ruff、format check、mypy 和 pytest。
4. OpenAPI Redocly lint。

单独执行：

```powershell
pnpm check:web
pnpm check:python
pnpm check:openapi
```

## 停止服务

使用 Compose 停止服务：

```powershell
docker compose stop
docker compose ps
```

禁止执行 `docker compose down -v`，该命令会删除 MySQL Volume 和本地数据。

检查 Web 宿主机端口：

```powershell
Get-NetTCPConnection -LocalPort 5173 -State Listen -ErrorAction SilentlyContinue
```

如仍有监听，只读查看占用进程：

```powershell
Get-NetTCPConnection -LocalPort 5173 -State Listen |
  Select-Object LocalPort, OwningProcess
```

确认属于本项目的残留进程后再终止，不要误杀其他程序。3306 是项目 MySQL 的容器内部端口，不应以宿主机 3306 是否监听判断项目 MySQL 暴露状态。

## 本地 Kubernetes 验证

项目已包含 Kind + Helm 最小部署链路，脚本位于 `scripts/kind/`：

- `create-cluster.ps1`：创建 Kind 集群。
- `load-images.ps1`：加载本地镜像。
- `deploy.ps1`：创建 Secret、执行 Helm 安装并等待迁移 Job 与所有 Deployment 就绪。
- `verify.ps1`：验证部署结果。
- `upgrade-rollback.ps1`：验证 Helm 升级与回滚。
- `uninstall.ps1`：卸载发布。
- `delete-cluster.ps1`：删除 Kind 集群。

当前本地验证结果：Kind 集群 `kind-ielts-platform-m0` 中 `db-migrate` Job 已完成，Web、Gateway、Business API、MySQL、Redis、AI Service 六个应用 Pod 全部 Running/Ready。Helm Chart 位于 `infra/helm/ielts-platform/`。

## 常见问题

### `uv` 找不到

确认 uv 0.13.12 已安装。当前 Windows 常见位置：

```powershell
$env:Path = "$HOME\.local\bin;$env:Path"
uv --version
```

### 端口被占用

Vite 使用 `strictPort`。如果 5173 被占用，会直接失败，不会自动切换端口。

检查：

```powershell
foreach ($port in 5173, 8080, 8081, 8000) {
  Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
}
```

### Gateway 返回 503

通常表示 Business API 未启动或已停止：

```text
SERVICE_UNAVAILABLE
```

这是当前 Gateway 的预期错误处理。先确认 8081 正在监听。

### Web 的 `/api` 请求失败

确认以下顺序：

```text
Web :5173
  -> Gateway :8080
  -> Business API :8081
```

Gateway 或 Business API 未启动时，Vite 代理请求会失败或返回 503。

### Maven Wrapper 使用了错误的 Java

运行：

```powershell
.\services\java\mvnw.cmd -version
```

必须使用 Java 21.0.4 和 Maven 3.9.4。

## 当前尚未实现

- 注册、登录、刷新令牌和用户权限。
- 个人空间、机构、教师和班级管理。
- 词汇、听力、阅读、写作和口语业务。
- 正式业务表与业务数据迁移。
- RocketMQ、Outbox 和 AI Worker。
- 真实 AI Provider、模型调用和 AI 评分。
- Java 与 Python 的业务内部调用。
- 文件上传和 OSS。
- 生产 ACK、ACR、RDS 与生产 TLS。
- GitHub Actions 远端运行验证。
- 依赖安全扫描、构建产物与发布版本规范。

## 文档

- `CODEX.md`：Codex 开发约束
- `docs/01-PROJECT-CHARTER.md`：项目章程
- `docs/02-PRD.md`：产品需求
- `docs/03-ARCHITECTURE.md`：系统架构
- `docs/04-DATABASE-DESIGN.md`：数据库设计
- `docs/05-API-CONTRACTS.md`：API 契约
- `docs/06-SECURITY.md`：安全要求
- `docs/07-DEV-ENVIRONMENT.md`：本地开发环境
- `docs/08-ALIYUN-DEPLOYMENT.md`：阿里云部署
- `docs/09-ASYNC-AI-WORKFLOWS.md`：异步 AI 工作流
- `docs/10-TESTING-QUALITY.md`：测试与质量
- `docs/11-ROADMAP.md`：实施路线
- `docs/12-MULTI-AGENT-WORKFLOW.md`：多智能体协作开发流程
- `docs/13-BRANCHING-AND-ENVIRONMENTS.md`：分支模型、环境与发布规范
- `docs/backlog/board.md`：任务看板
- `AGENTS.md`：AI agent 协作与写权限规则
- `docs/adr/`：架构决策记录

## 重要说明

- 本文档描述的是工程基础阶段，不是完整 IELTS 产品。
- AI 评分只能是学习辅助反馈，不是官方 IELTS 成绩。
- 不提交真实密钥、证书、用户数据或生产数据。
- 题目、音频、范文和阅读材料必须使用自制或已获授权的内容。
