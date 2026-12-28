# 07 — 本地开发与工程环境

> 状态：有效
> 依据：实际代码、Flyway 迁移、`contracts/openapi/platform.yaml`、自动化测试
> 最后核对：2026-12-26

## 1. 当前仓库结构

```text
ielts-platform/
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
├── pnpm-lock.yaml
├── data/                            # 运行时数据（.gitignore）：vocab-audio/{uk,us} 发音 mp3
├── tools/                           # 一次性数据工具：vocab-audio 抓音频/音标、vocab-illustrations 生成词库插图
├── infra/                           # helm / kind / mysql / redis
└── _local/                          # 本机工作区（.gitignore）：db-backups、docker-ctx、ui-verify
```

本仓库已有完整工程结构；任何 agent 接入时先读现状，不得重建、覆盖或"整理"掉既有实现。

当前本地全项目检查脚本位于 `scripts/ci-check.mjs`。仓库目前没有 `infra/scripts/`；未来基础设施阶段如增加 Windows 专用脚本，再统一放入 `infra/scripts/` 并使用 PowerShell。CI 直接调用各项目的构建和测试命令。

### 1.1 不在 Git 里的数据资产（换机器必须重建）

| 目录 | 内容 | 体积 | 重建方式 |
|---|---|---|---|
| `data/vocab-audio/uk` | 词库英音 mp3（`/audio/uk/<slug>.mp3`） | 379 MB / 14929 文件 | `python tools\vocab-audio\fetch_audio_accent.py --accent uk` |
| `data/vocab-audio/us` | 词库美音 mp3（`/audio/us/<slug>.mp3`） | 63 MB / 5054 文件 | `python tools\vocab-audio\fetch_audio_accent.py --accent us` |
| `secrets/` | MySQL root 密码、JWT 密钥 | 小 | 按 §10 重新生成 |
| `_local/` | 本机工作区：`db-backups`（mysqldump）、`docker-ctx`（离线打包上下文）、`ui-verify`（截图脚本与 shots） | 数百 MB | 按需重建，不属于代码 |

`compose.yaml` 把 `./data/vocab-audio` 只读挂到 web 容器的 `/usr/share/nginx/html/audio`；这些目录缺失时页面音频全部 404（不影响启动，也不影响测试）。音标与音频怎么回填见 `tools/vocab-audio/README.md`。

词库插图走另一条路：SVG 很小（226 个文件合计约 0.4 MB），**直接入库**到 `apps/web/public/illustrations/`，随 web 镜像发布在 `/illustrations/<码位>.svg`，所以新克隆的仓库不需要额外下载。版权与来源见该目录的 `ATTRIBUTION.md`（Twemoji，CC-BY 4.0）。重新生成：`python tools\vocab-illustrations\fetch_illustrations.py --words <词表tsv>`，映射表在 `tools/vocab-illustrations/emoji_map.json`。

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
| FastAPI | 0.168.3 |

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

`compose.yaml` 里 `db-migrate` 与 `business-api` 都使用**预构建镜像** `ielts-business-api:m0-60`，镜像内已打包 `db/migration/*.sql`。
**只改仓库里的 SQL、不重建镜像，`db-migrate` 跑的还是旧 jar 里的旧迁移**——看起来"迁移已执行"，实际新版本根本没进库。

新增/修改迁移后的正确流程：

```powershell
# 1. 重建镜像（构建上下文是 services/java，不是 business-api 子目录）
docker build -t ielts-business-api:m0-60 -f services/java/business-api/Dockerfile services/java

# 1b. 无法联网拉 Maven 依赖时（离线机），改走「本地先打包 + 只拷贝 jar」的临时上下文：
#     $env:JAVA_HOME='D:\JAVAJDK21'; cd services/java; .\mvnw.cmd -o -B -pl business-api -am -DskipTests package
#     把 business-api/target/business-api-0.2.0.jar 复制到 `_local\docker-ctx\`（该目录已有只 COPY jar 的 Dockerfile）
#     docker build -t ielts-business-api:m0-60 _local\docker-ctx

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

## 6.1 演示与端到端冒烟

一键起全栈（镜像 tag 与 `compose.yaml` 一致，当前 business-api `m0-59`（web `m0-80` / gateway `m0-9` / ai `m0-11`））：

```powershell
docker compose up -d --wait
docker compose ps                 # 四个应用 + mysql + redis 全部 healthy
```

创建管理员（注册 + 提权，幂等；管理员账号不写进迁移种子数据）：

```powershell
pwsh scripts/dev/create-admin.ps1 -Email admin@ielts.local -Password 'AdminDemo!2026'
```

跑端到端冒烟（14 项：入口、登录、列表、详情、越权 403、停用、幂等、过期守卫 409、
同目标 400、CSV 导出、匿名 401）：

```powershell
pwsh scripts/e2e/smoke.ps1 -AdminEmail admin@ielts.local -AdminPassword 'AdminDemo!2026'
```

冒烟会注册一个 `e2e+<随机>@example.com` 的临时学员用于 403 校验，不改其他数据；
清理时按该前缀删即可。浏览器入口固定为 `http://localhost:5173`。

写作批改链路验收（12 项：提交 → 轮询 → 报告结构 → 同文幂等 → `model_id` 引擎口径）：

```powershell
pwsh scripts/e2e/writing-review.ps1 -StudentEmail ui.check.1225@example.com -StudentPassword 'UiCheck!2026Pass'
```

该脚本每次用唯一正文避开同文去重，结束会按 `reviewId` 精确删除自己产生的记录（`-KeepData` 可保留，`-SkipDbCheck` 可跳过 `model_id` 校验）。

词汇链路验收（脚本参数是强制项，少传会直接报「缺少 Mandatory 参数」）：

```powershell
# 生词本解析字段 9 项（只读，可反复跑；需要学员 + 管理员两个账号，管理员用来验 403）
pwsh scripts/e2e/vocabulary-notebook.ps1 `
  -StudentEmail ui.check.1225@example.com -StudentPassword 'UiCheck!2026Pass' `
  -AdminEmail admin@ielts.local -AdminPassword 'AdminDemo!2026'

# 词书/计划/自建词书 70 项（会自建 e2e 词书，结束时清理自己建的数据）
pwsh scripts/e2e/vocabulary-books.ps1 -AdminEmail admin@ielts.local -AdminPassword 'AdminDemo!2026'
```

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

---

<!-- 以下两节由 10-TESTING-QUALITY.md 与 13-BRANCHING-AND-ENVIRONMENTS.md 于 2026-12-24 合并进来，原文件已删除。 -->

## 10 — 测试策略与质量门禁

### 1. 测试层级

- Unit：领域规则、状态机、校验、计算逻辑
- Integration：数据库、Redis、MQ、OSS 适配器
- API：鉴权、角色边界、错误结构、分页和幂等
- E2E：关键用户旅程
- Contract：前后端 OpenAPI 契约
- Security：越权、IDOR、注入、上传和限流
- Performance：核心 API、AI 任务吞吐、队列积压
- Resilience：MQ 中断、模型超时、Pod 重启、数据库短暂不可用

### 2. 必须覆盖的关键测试

- 未登录用户访问受保护 API 被拒绝。
- 学员 A 不能读取或修改学员 B 的数据（IDOR）。
- 学员访问 `/api/v1/admin/**` 一律 403；非本人令牌不得操作他人资源。
- 同一 Idempotency-Key 重复提交不会重复创建任务或扣费。
- Outbox 事件在发布失败后可重新投递。
- MQ 重复投递不会重复生成报告。
- AI Provider 超时后任务按策略重试。
- 超过最大重试次数进入 FAILED/死信处理。
- 文件下载必须经过授权。
- AI 输出格式错误时不会被当成成功报告保存。

### 3. CI 质量门禁

每次 PR：
1. 格式与 lint
2. 单元测试
3. 集成测试（可用时）
4. 构建
5. 依赖和镜像安全扫描
6. OpenAPI/契约检查
7. 迁移检查

失败必须阻止合并，例外需明确审批并记录。

### 4. Definition of Done

- 功能符合需求和权限规则；
- 有必要的单元/集成/API 测试；
- API 文档和配置说明同步；
- 数据库迁移可执行；
- 日志、错误码和 traceId 完整；
- 不包含密钥和敏感数据；
- 本地运行步骤可复现；
- 代码格式、lint、测试和构建通过；
- 已记录已知限制和后续事项。

---

## 13 — 分支模型、环境与发布规范

> 目标：单人 + 多 agent 也能按企业标准交付：谁能改哪个分支、代码怎么从开发走到生产、每个环境用什么数据，都有明确规则。
> 相关：`AGENTS.md`（协作流程与写权限、质量门禁的唯一权威；原 `10-TESTING-QUALITY.md` 与 `12-MULTI-AGENT-WORKFLOW.md` 已于 2026-12-24 合并进 `AGENTS.md` 与本文，原文件已删）。

---

### 1. 三个环境（运行时目标，不是分支）

| 环境 | 名称 | 用途 | 数据 | 部署来源 | 访问方式 |
|---|---|---|---|---|---|
| 本地开发 | `development` | 日常编码、单元测试 | 本地 Docker Volume，可随时重建 | 开发者本机 `docker compose up` | `http://localhost:5173` |
| 测试 / 预发 | `test`（staging） | 集成验证、验收、演示 | 独立 MySQL/Redis，**禁止使用生产数据** | `release/*` 分支或手动触发 | 内网域名 / 临时公网（待配置） |
| 生产 | `production` | 真实用户 | 生产 RDS/Redis，最小权限账号 | `main` 上的 `vX.Y.Z` 标签，人工审批（审批规则需 GitHub Pro） | 正式域名 + TLS |

关键认知：

- **环境不是分支。** 分支是代码线，环境是部署目标。`develop` 不等于“测试环境”，`main` 也不等于“生产已上线”。
- 同一份镜像应当在 test 验证后**原样**晋升到 production，不在生产重新构建。
- 环境差异只体现在配置与密钥，不体现在代码分支上。

当前阶段只有本地环境是真实可用的；test / production 先在 GitHub Environments 中占位，等云资源（ACK / ACR / RDS）确定后接部署流水线。

---

### 2. 分支模型（Git Flow-lite）

```text
main        ●────────────●──────────────●──────→  生产，只接受 release / hotfix
             \          /              /
release/*     ●──●──●──●              /          验收分支，只修 bug
               \                     /
develop     ●───●───●───●───●───●───●────────→  默认分支，集成分支
             \     /     \     /
feature/*     ●───●       ●───●                  单个任务，短生命周期
```

| 分支 | 来源 | 合入目标 | 生命周期 | 规则 |
|---|---|---|---|---|
| `main` | — | — | 永久 | 生产代码；禁止直接 push；只接受 `release/*`、`hotfix/*` 的 PR；必须 CI 全绿；线性历史；禁止 force push / 删除 |
| `develop` | `main` | — | 永久 | **默认分支**；所有 `feature/*` 合入；必须 CI 全绿；禁止直接 push |
| `feature/<task-id>` | `develop` | `develop` | ≤ 3 天 | 一个任务一条；命名与看板任务 ID 一致，如 `feature/m1-1-t04` |
| `release/vX.Y.Z` | `develop` | `main` + `develop` | 1–5 天 | 只修 bug、改版本号、补文档；**不合并新功能** |
| `hotfix/<task-id>` | `main` | `main` + `develop` | ≤ 1 天 | 只修线上问题；合入后打 patch 标签 |

补充规则：

- 分支存活超过 3 天必须拆分或重开，避免长期分叉。
- 所有合并走 PR，PR 标题格式：`<type>(<scope>): <summary>`，type 取 `feat|fix|docs|refactor|test|chore|ci`。
- 合并策略：squash merge（保持 `develop` 历史干净），`main` 只接受来自 release/hotfix 的合并提交。
- 禁止 `git push --force` 到 `main` / `develop`。

---

### 3. 版本与标签

- 语义化版本：`vMAJOR.MINOR.PATCH`，例如 `v0.1.0`、`v0.2.0`、`v0.2.1`。
- 标签**只在 `main` 上打**，且必须指向通过 CI 的提交。
- `MAJOR`：不兼容的 API/数据变更；`MINOR`：向后兼容的功能；`PATCH`：向后兼容的修复。
- 每个标签附 Release Notes（自动生成 + 人工补充“数据库迁移 / 配置变更 / 已知问题”）。
- 版本号同步位置：`package.json`、`services/java/pom.xml`、`services/ai-service/pyproject.toml`。

---

### 4. 代码如何从开发走到生产

```text
1. 从 develop 切 feature/<task-id>（worktree 隔离）
2. 开发 + 自检 + PR 到 develop
3. CI 四门禁全绿 + 审查通过 → squash 合入 develop
4. 准备发布：从 develop 切 release/vX.Y.Z，只修 bug、改版本号
5. 部署 release 分支到 test 环境，跑 smoke / 验收
6. 验收通过：PR release → main，审批后合并
7. 在 main 打 vX.Y.Z 标签 → 触发 Release 工作流
8. 部署该标签到 production，跑生产 smoke
9. 把 release 分支回合并到 develop（避免修复丢失）
```

线上紧急问题：

```text
main → hotfix/<task-id> → 修复 + 测试 → PR 到 main → 打 vX.Y.(Z+1)
→ 部署 production → 回合并到 develop
```

---

### 5. 环境配置与密钥

| 配置项 | development | test | production |
|---|---|---|---|
| `APP_ENV` | `development` | `test` | `production` |
| 数据库 | 本地 MySQL 容器 | 独立实例，脱敏数据 | 生产 RDS，最小权限账号 |
| Redis | 本地容器 | 独立实例 | 生产实例 |
| 密钥来源 | `secrets/`（不入库） | GitHub Environment secrets | KMS / Secrets Manager |
| 日志级别 | `INFO` / `DEBUG` 可调 | `INFO` | `INFO`，禁止 `DEBUG` |
| 错误详情 | 可含 traceId | 可含 traceId | 仅 traceId，绝不返回堆栈 |

规则：

- `.env.example` 是唯一模板，新增配置必须同步更新。
- 每个环境独立密钥，禁止跨环境复用。
- 生产数据不得导入测试环境；需要样本时用脱敏或合成数据。
- 数据库迁移遵循 expand-and-contract：先加字段/表 → 发布兼容代码 → 再清理旧结构。

---

### 6. CI / CD 工作流

| 工作流 | 触发 | 做什么 |
|---|---|---|
| `.github/workflows/ci.yml` | PR 到 `main`/`develop`；push 到 `main`/`develop`/`release/**`/`hotfix/**`；可被复用 | Web / Java / Python / OpenAPI 四段检查；同分支新提交自动取消旧运行 |
| `.github/workflows/release.yml` | push 标签 `v*.*.*` | 先复用 CI，再创建 GitHub Release（自动生成说明） |

门禁即合并条件（与 `AGENTS.md` §6 一致；原 `10-TESTING-QUALITY.md` 已并入）：

- Web：类型检查、ESLint、Prettier、Vitest、生产构建。
- Java：Maven Wrapper 多模块 `verify`。
- Python：Ruff、format、mypy、pytest。
- OpenAPI：Redocly lint。

部署流水线在云资源确定后新增（构建镜像 → 推送 ACR → Helm 升级 ACK）。当前不创建“假部署”工作流，避免绿色假象。

---

### 7. 分支保护（2026-12-28 起已在服务端生效）

**现状**：仓库已于 2026-12-28 由 private 转为 **public**，`develop`、`main` 的服务端分支保护已写入并回读确认（此前 Free 私有仓库一律 403：`Upgrade to GitHub Pro or make this repository public to enable this feature.`）。

平台侧生效后，仍保留三层兜底：

1. **本地 `pre-push` 钩子**：直接推送 `main` / `develop` 会被拒绝，必须走 PR。
   安装：`.\scripts\dev\setup-git.ps1`（新克隆仓库后执行一次）。
2. **CI 门禁**：`main` / `develop` / `release/**` / `hotfix/**` 的 push 与 PR 都会跑四段检查。
3. **流程约束**：PR 模板、`AGENTS.md` 写权限、L1 统一合并。

该配置已于 2026-12-28 按「转 public」这条路径实际执行并回读确认；需要重建时，设置 `GITHUB_TOKEN` 复跑脚本：

```powershell
$env:GITHUB_TOKEN = "<有 repo 权限的 token>"
.\scripts\github\apply-branch-protection.ps1
```

目标配置：

| 设置 | `main` | `develop` |
|---|---|---|
| 禁止直接 push | ✅ | ✅ |
| 必须走 PR | ✅ | ✅ |
| 必需状态检查 | Web / Java / Python / OpenAPI | 同左 |
| 分支必须最新 | ✅ | ✅ |
| 线性历史 | ❌ 未启用（保留合并提交） | 同左 |
| 禁止 force push | ✅ | ✅ |
| 禁止删除 | ✅ | ✅ |
| 必须解决评论 | ✅ | ✅ |
| 必需审批数 | 0（单人阶段） | 0（单人阶段） |

说明：单人开发无法给自己审批，所以审批数设为 0，用“必需状态检查 + 线性历史”兜底。团队扩到 2 人以上时改为 1 个审批 + `CODEOWNERS`。

---

### 8. 多 agent 与分支的配合

- 子 agent 只能推 `feature/*` / `hotfix/*`，**永远不能 push `main` / `develop`**。
- PR 可以由 L1（主控）创建，合并也只有 L1 执行。
- 每个 agent 一个 worktree，目录名 = 任务 ID，分支名 = `feature/<任务ID>`：

```powershell
.\scripts\dev\worktree.ps1 -Action new -Task m1-1-t04          # 基于 develop
.\scripts\dev\worktree.ps1 -Action new -Task fix-login -Kind hotfix  # 基于 main
```

- 合并前在 worktree 内 rebase 目标分支，再由 L1 跑 `.\scripts\dev\gate.ps1`。

---

### 9. 发布前检查清单

- [ ] `develop` 上 CI 全绿，无未解决评论
- [ ] 版本号已同步（`pom.xml`、`pyproject.toml`、`apps/web/package.json`、根 `package.json`、`Chart.yaml`、`contracts/openapi/platform.yaml`、`src/ai_service/__init__.py` 与 `main.py` 的版本常量；另需改两个 Dockerfile 里的 jar 文件名）
- [ ] 数据库迁移在空库与现有库都验证过
- [ ] test 环境完成 smoke：注册/登录/核心页面/健康检查
- [ ] 变更说明包含：新功能、配置变更、迁移、已知问题
- [ ] 回滚方案：上一镜像标签 + 迁移回滚策略
- [ ] 生产审批人已确认
- [ ] 发布后 30 分钟内观察错误率、延迟、日志

---

### 10. 首次配置清单（GitHub 侧）

已完成（由主控通过 API 配置）：

- 远端 `origin`，`main` / `develop` 推送
- 默认分支 `develop`
- GitHub Environments：`test`、`production`（已创建；production 人工审批需 Pro）
- 标签 `v0.1.0`（2026-12-24）、`v0.2.0`（2026-12-28）
- 本地 `pre-push` 钩子（`core.hooksPath=.githooks`）
- 仓库可见性 **public**（2026-12-28），`develop` / `main` 服务端分支保护已落地

仍受 GitHub Free 限制、暂未完成：

- 环境审批规则（production 的 Required reviewers 需 Pro；环境本身已创建）。补齐方式是
  Settings → Environments → production 添加 Required reviewers。

待人工确认（涉及账号安全或付费资源）：

- Actions 允许 GitHub 托管的 runner（默认已允许）
- 开启 Secret Scanning / Dependabot alerts（仓库 Settings → Code security）
- test / production 的实际部署目标与域名
- 团队扩展后：把必需审批数改为 1，并启用 `CODEOWNERS`
