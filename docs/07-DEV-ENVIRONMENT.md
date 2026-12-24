# 07 — 本地开发与工程环境

## 1. 当前仓库结构

```text
ielts-platform/
├── CODEX.md
├── README.md
├── docs/
├── apps/
│   └── web/                         # Vue 3 + TypeScript + Vite
├── services/
│   ├── java/
│   │   ├── pom.xml                  # Maven 聚合与依赖版本管理
│   │   ├── api-gateway/             # Spring Cloud Gateway
│   │   └── business-api/            # Spring Boot 模块化单体
│   └── ai-service/                  # Python 3.12 + FastAPI
├── contracts/
│   └── openapi/
│       └── platform.yaml
├── scripts/
│   └── ci-check.mjs
├── .github/
│   └── workflows/
│       └── ci.yml
├── .editorconfig
├── .gitattributes
├── .gitignore
├── .tool-versions
├── .env.example
├── package.json
├── pnpm-workspace.yaml
└── pnpm-lock.yaml
```

Codex 必须先检查已有仓库结构；如果已有项目，不得强制重建或覆盖。

当前本地全项目检查脚本位于 `scripts/ci-check.mjs`。仓库目前没有 `infra/scripts/`；未来基础设施阶段如增加 Windows 专用脚本，再统一放入 `infra/scripts/` 并使用 PowerShell。CI 直接调用各项目的构建和测试命令。

## 2. 当前实施状态

M0-4.4 已完成：

- pnpm Workspace、Maven Wrapper、Vue Web 和 FastAPI AI Service。
- 四个应用服务与 MySQL 8.4 的 Docker Compose 编排。
- MySQL 初始化、账号权限、网络隔离和 named volume 持久化。
- Business API 的 Spring JDBC、MySQL Connector/J 和 HikariCP。
- Business API 使用 `ielts_app` 连接 `ielts_platform`。
- 数据库密码通过 Config Tree Secret 注入。
- 数据库 readiness、连接失败检测和恢复。
- Request ID、既有 Health API 和 Web → Gateway → Business API 链路。

尚未实施：

- Flyway 和正式数据库迁移。
- 正式 IELTS 业务表。
- Redis。
- Kind 集群和 Helm Chart。
- RocketMQ 和 AI Worker。
- AI Provider 和真实模型调用。
- Java 到 Python 的业务内部调用。
- GitHub Actions 远端实际运行验证。

完整的本地安装、启动、验证和停止命令以根 `README.md` 为准。

## 3. 固定版本

| 工具 | 版本 |
|---|---:|
| Node.js | 24.19.0 |
| pnpm | 11.25.0 |
| JDK | 21.0.4 |
| Maven Wrapper | 3.9.4 |
| Python | 3.12.16 |
| uv | 0.13.12 |
| Spring Boot | 4.2.0 |
| Spring Cloud | 2026.0.0 |
| Spring Cloud Gateway | 5.1.0 |
| Vue | 3.5.47 |
| Vite | 8.4.1 |
| TypeScript | 6.0.3 |
| FastAPI | 0.165.1 |

建议开发机安装：

- Git
- Node.js 24.19.0
- pnpm 11.25.0
- JDK 21.0.4
- Python 3.12.16
- uv 0.13.12
- Docker Engine/Desktop（后续容器阶段需要）
- kubectl（后续 Kind 阶段需要）
- Kind（后续）
- Helm（后续）

具体版本写入 `.tool-versions`、`pyproject.toml`、Maven Wrapper 配置、pnpm lockfile 或容器构建文件。

### 工具安装

Node.js：

- 从 Node.js 官方下载页安装 `24.19.0`：https://nodejs.org/en/download
- 使用 `node --version` 验证。
- Corepack 随 Node.js 提供，用于激活项目固定的 pnpm：

```powershell
corepack enable
corepack prepare pnpm@11.25.0 --activate
pnpm --version
```

JDK：

- 推荐 Eclipse Temurin JDK `21.0.4`：https://adoptium.net/temurin/releases/
- 使用 `java -version` 验证。
- Windows 需要时设置用户级 `JAVA_HOME`，并将 `%JAVA_HOME%\bin` 加入 PATH。
- 项目已提交 Maven Wrapper，不需要安装全局 Maven。
- Windows 使用 `mvnw.cmd`，Linux/macOS 使用 `mvnw`；Wrapper 固定 Maven `3.9.4`。

uv：

```powershell
powershell -ExecutionPolicy Bypass -c "irm https://astral.sh/uv/0.13.12/install.ps1 | iex"
```

安装后重新打开 PowerShell，并执行：

```powershell
uv --version
```

如果找不到 `uv`，不要假定固定安装目录。根 `README.md` 提供了定位实际路径、临时修改当前会话 PATH 和永久加入 Windows 用户 PATH 的命令。

## 4. 服务端口

| 服务 | 端口 | 宿主机访问 |
|---|---:|---|
| Web / Nginx | 8080 | `http://localhost:5173` |
| API Gateway | 8080 | 不发布 |
| Business API | 8081 | 不发布 |
| MySQL | 3306 | 不发布 |
| AI Service | 8000 | 不发布 |

调用链：

```text
Web :5173
  -> Gateway :8080
  -> Business API :8081
  -> MySQL :3306（data-network）

AI Service :8000 独立运行
```

Business API 使用 `ielts_app` 和 Config Tree Secret 连接 MySQL。Gateway、Web、AI Service 不直接连接 MySQL。

## 5. 本地启动

建议先安装锁定依赖：

```powershell
pnpm install --frozen-lockfile

Push-Location .\services\ai-service
uv sync --locked
Pop-Location
```

MySQL 和 Business API 使用 Docker Secret。首次启动前确认以下文件存在，且不要提交到 Git：

```text
secrets/mysql_root_password
secrets/mysql_app_password
secrets/mysql_migrator_password
```

执行 Secret 预检查：

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\check-mysql-secrets.ps1
```

推荐使用 Docker Compose 启动完整本地环境：

```powershell
docker compose config
docker compose up -d --wait
docker compose ps
```

`docker compose config` 不会检查 Secret 源文件是否存在，因此必须先执行 Secret 预检查。

服务说明：

- MySQL 使用固定 Digest 镜像，仅加入 `data-network`。
- Business API 同时加入 `backend-network` 和 `data-network`。
- Business API 通过 Config Tree 读取 `/run/secrets/spring.datasource.password`。
- 只有 Web 发布宿主机端口 `5173`。
- AI Service 保持独立运行，不加入 SQL 请求链路。

Business API 的默认配置依赖 Compose 服务名 `mysql` 和容器内 `/run/secrets`，不要在宿主机直接使用默认配置启动 Business API。

启动顺序由 Compose 依赖管理：

1. MySQL healthy。
2. Business API healthy，包含数据库 readiness。
3. Gateway healthy。
4. Web healthy。
5. AI Service 独立 healthy。

### 5.1 新增迁移后必须重建镜像（血泪教训）

`compose.yaml` 里 `db-migrate` 与 `business-api` 都使用**预构建镜像** `ielts-business-api:m0-8`，镜像内已打包 `db/migration/*.sql`。
**只改仓库里的 SQL、不重建镜像，`db-migrate` 跑的还是旧 jar 里的旧迁移**——看起来"迁移已执行"，实际新版本根本没进库。

新增/修改迁移后的正确流程：

```powershell
# 1. 重建镜像（构建上下文是 services/java，不是 business-api 子目录）
docker build -t ielts-business-api:m0-8 -f services/java/business-api/Dockerfile services/java

# 2. 起库并执行迁移
docker compose up -d mysql
docker compose run --rm db-migrate

# 3. 核对：版本号、success、表清单
docker compose exec -T mysql mysql -u root -p"$(Get-Content secrets/mysql_root_password)" -e "USE ielts_platform; SELECT version,success FROM flyway_schema_history; SHOW TABLES;"
```

判定通过：`flyway_schema_history` 中新版本 `success=1`，且日志出现 `Successfully applied N migration ... now at version vXX`。

## 6. 健康检查

仅 Web 发布宿主机端口。Business API、Gateway、MySQL 和 AI Service 的健康检查应从容器内部执行：

```powershell
docker compose exec -T business-api wget -qO- http://127.0.0.1:8081/actuator/health/liveness
docker compose exec -T business-api wget -qO- http://127.0.0.1:8081/actuator/health/readiness

docker compose exec -T api-gateway wget -qO- http://127.0.0.1:8080/actuator/health/liveness
docker compose exec -T api-gateway wget -qO- http://127.0.0.1:8080/actuator/health/readiness

docker compose exec -T ai-service python -c "import urllib.request; print(urllib.request.urlopen('http://127.0.0.1:8000/health/liveness', timeout=2).read().decode())"
docker compose exec -T ai-service python -c "import urllib.request; print(urllib.request.urlopen('http://127.0.0.1:8000/health/readiness', timeout=2).read().decode())"
```

Business API readiness 包含数据库 `SELECT 1`。MySQL 不可用时 Business API liveness 应为 UP，readiness 应为 DOWN。

Web 代理链路：

```powershell
$response = Invoke-WebRequest `
  http://localhost:5173/api/v1/health `
  -Headers @{"X-Request-Id"="web-chain-123"}

$response.StatusCode
$response.Headers["X-Request-Id"]
($response.Content | ConvertFrom-Json).meta.traceId
```

## 7. 全项目检查

```powershell
pnpm ci:check
```

执行顺序：

1. Web 类型检查、Lint、格式检查、Vitest 和生产构建。
2. Maven Wrapper 完整多模块验证。
3. Python Ruff、format check、mypy 和 pytest。
4. OpenAPI Redocly lint。

单独执行：

```powershell
pnpm check:web
pnpm check:python
pnpm check:openapi
```

## 8. 停止与端口排查

使用 Compose 停止服务：

```powershell
docker compose stop
docker compose ps
```

禁止为了停止服务执行：

```text
docker compose down -v
```

该命令会删除 MySQL Volume 和本地数据库数据。

检查 Web 发布端口：

```powershell
Get-NetTCPConnection -LocalPort 5173 -State Listen -ErrorAction SilentlyContinue
```

如端口仍被占用：

```powershell
Get-NetTCPConnection -LocalPort 5173 -State Listen |
  Select-Object LocalPort, OwningProcess
```

确认属于本项目后再终止，不要误杀其他程序。3306 是容器内部端口，不应作为项目 MySQL 暴露到宿主机的判断依据。

## 9. 容器运行规范

项目已具备四个应用容器和 MySQL Compose 编排：

- 镜像使用固定版本或 Digest，禁止 `latest`。
- 容器使用非 root 用户运行应用进程。
- 密码通过 Secret 或 Config Tree 注入。
- Business API readiness 包含数据库可用性。
- 只有 Web 发布宿主机端口。
- MySQL 数据使用 named volume。
- Kind、Helm 和 ACK 尚未实施。

## 10. 配置文件与 Secret

提供 `.env.example`，只包含占位符。不要把真实 `.env`、密码、Token、证书或生产数据提交到仓库。

数据库密码位于 Git 忽略的 `secrets/` 目录：

```text
secrets/mysql_root_password
secrets/mysql_app_password
secrets/mysql_migrator_password
```

规则：

- MySQL 初始化使用 root、应用和迁移账号 Secret。
- Business API 只挂载 `mysql_app_password`。
- Gateway、Web、AI Service 不获取数据库 Secret。
- Business API 容器设置 `SPRING_CONFIG_IMPORT=configtree:/run/secrets/`。
- Business API 通过 `/run/secrets/spring.datasource.password` 和 Config Tree 读取应用账号密码。
- Redis、RocketMQ 和 AI Provider 配置尚未接入。

## 11. 代码质量

- 前端：ESLint、Prettier、TypeScript strict。
- Java：Maven 编译、单元测试和 Spring Boot 多模块验证。
- Python：Ruff lint、Ruff format、mypy、pytest。
- 提交前执行 `pnpm ci:check`。
- 关键业务逻辑必须有测试，不以快照测试代替业务断言。

## 12. MySQL 备份脚本

备份脚本位于 `scripts/db/backup-mysql.ps1`，仅生成备份，不修改数据库数据：

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\db\backup-mysql.ps1
```

行为约定：

- 默认数据库为 `ielts_platform`，输出目录为 `backups/mysql`。
- 文件名使用时间戳，例如 `ielts_platform-20261205-130603.sql`。
- 脚本以独占创建方式生成文件，不覆盖已有备份。
- 同步生成同名 `.sha256` 校验文件，格式为 `HASH  FILENAME`。
- 备份文件使用 UTF-8 无 BOM 写入，避免恢复时引入 BOM。
- 失败时清理当次未完成的备份和临时 stderr 文件，不删除历史备份。
- 脚本不输出数据库密码；密码在 MySQL 容器内从 Secret 文件读取。

本次阶段只验证备份生成与完整性校验，不执行数据库恢复。恢复脚本 `scripts/db/restore-mysql.ps1` 会创建隔离测试数据库，必须在用户明确授权后单独执行。
