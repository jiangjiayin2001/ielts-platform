# M0 实施成果核验与测试补齐报告

- 核验日期：2026-12-05
- 核验时间：约 12:51～13:05 GMT+8
- 核验方式：只读检查 + 非破坏性测试
- 项目目录：`E:\桌面\ielts-platform`
- 重要约束：本次未执行任何 Git 写操作、未修改代码/配置、未覆盖数据库或 Docker Volume、未输出任何 Secret 内容

状态定义：

- `IMPLEMENTED`：代码/配置已存在，但缺少当前充分验证
- `VERIFIED`：存在本次或当前有效的测试证据
- `MISSING`：尚未实现
- `BLOCKED`：存在阻塞，无法安全完成验证
- `NEEDS_DECISION`：需要用户进行架构、范围或业务决策

---

## 1. 当前真实 M0 状态总表

| 阶段 | 状态 | 主要依据 | 未覆盖项 |
|---|---|---|---|
| M0-1 架构基线与技术选型 | VERIFIED | `docs/01-PROJECT-CHARTER.md`、`docs/03-ARCHITECTURE.md`、`docs/adr/0001`、`docs/adr/0002` 均存在且与当前边界一致 | 文档仍有旧版 M0-4 拆分与 Kind/Helm 范围冲突 |
| M0-2 Monorepo 工程初始化 | VERIFIED | pnpm/Maven/uv 三套工程锁文件存在；Web、Gateway、Business API、AI Service 测试本次全部通过 | 宿主 Node 版本与锁定版本不一致，但测试仍通过 |
| M0-3 Docker 容器化与 Compose | VERIFIED | `docker compose config --quiet`=0；7 个服务；网络隔离、MySQL、Redis、HTTP 链路本次实测通过 | 未重新构建镜像 |
| M0-4.1 数据库基础架构设计 | IMPLEMENTED | 设计文档存在；账号、网络、Volume、迁移职责有明确边界 | 文档含旧版阶段拆分和旧健康检查描述；文件名异常 |
| M0-4.2.1 MySQL 官方镜像核验 | VERIFIED | `compose.yaml` 固定 Digest；运行时 MySQL 8.4.13 | 无 |
| M0-4.2.2 MySQL 初始化与账号权限 | VERIFIED | 初始化脚本存在；当前 grants 与 `ielts_app`/`ielts_migrator` 设计一致；无 `root@%` | 无 |
| M0-4.3 MySQL Compose 接入与持久化 | IMPLEMENTED | MySQL healthy；volume 存在；网络隔离、SELECT 1 本次通过 | 未重新执行写数据→重启→复读的持久化演练 |
| M0-4.4 JDBC / HikariCP / readiness | VERIFIED | Java 测试 27/27；health endpoint 200；readiness 含数据库 `SELECT 1` | 默认 `mvnw test` 在当前沙箱因 Mockito self-attach 失败，需 JVM 开关 |
| M0-4.5 Flyway 迁移体系 | VERIFIED | `V1__verify_migration_pipeline.sql` 存在；Compose 库中 `flyway_schema_history` 有 V1 成功记录；Kind `db-migrate` Job Complete | 未验证迁移失败路径与 repair 流程 |
| M0-4.6 数据库健康检查与故障处理 | IMPLEMENTED | liveness/readiness 分离、数据库 readiness、故障恢复历史报告存在 | 连接池异常、初始化失败日志、敏感信息脱敏未逐项复验 |
| M0-4.7 数据库备份与恢复 | BLOCKED | 备份/恢复脚本存在；备份脚本本次运行失败；恢复演练未执行 | 备份脚本参数传递失败；恢复需创建临时库，未授权执行 |
| M0-5 Redis 接入 | IMPLEMENTED | Redis healthy、PONG；固定镜像 Digest、Secret、cache-network、redis-data volume；Java Redis 客户端与探针代码存在 | 真实缓存场景、TTL、失效、降级未验证 |
| M0-6 配置与密钥管理 | IMPLEMENTED | `.env.example`、ConfigTree、环境变量校验、Secret 预检脚本、Git 忽略规则均存在；泄露扫描通过 | development/test/production 未完全隔离；生产配置清单未完成 |
| M0-7 日志、追踪与监控 | IMPLEMENTED | Request ID 透传实测通过；ECS 结构化日志、Prometheus 指标、AI 自定义指标代码存在 | 跨服务日志关联、监控后端选型未定 |
| Kind + 最小 Helm | VERIFIED | Kind 集群与 Helm release `deployed`；6 个应用 Pod Running；`db-migrate` Complete；集群内与 NodePort HTTP 链路通过 | 是否纳入 M0 正式范围仍需用户裁决 |
| M0-8 自动化测试与 CI/CD | BLOCKED | GitHub Actions 工作流文件存在；Web/Java/Python/OpenAPI 逐项本地检查通过 | 聚合 `ci:check` 失败；远端 CI 未授权；无镜像构建、安全扫描、产物与版本规范 |

---

## 2. 每个阶段对应的代码和配置文件

| 阶段 | 代码/配置文件 |
|---|---|
| M0-1 | `docs/01-PROJECT-CHARTER.md`、`docs/02-PRD.md`、`docs/03-ARCHITECTURE.md`、`docs/adr/0001`、`docs/adr/0002` |
| M0-2 | `package.json`、`pnpm-lock.yaml`、`pnpm-workspace.yaml`、`services/java/pom.xml`、`services/java/api-gateway/`、`services/java/business-api/`、`services/ai-service/pyproject.toml`、`apps/web/` |
| M0-3 | `compose.yaml`、四个 Dockerfile、`apps/web/nginx.conf`、`infra/mysql/`、`infra/redis/`、`scripts/kind/` |
| M0-4.1 | `docs/04-DATABASE-DESIGN.md`、`docs/milestones/新建 文本文档.txt`（内容为 M0-4.1 设计，文件名异常） |
| M0-4.2.1/4.2.2 | `compose.yaml`、`infra/mysql/init/01-create-database-and-accounts.sh`、`scripts/check-mysql-secrets.ps1` |
| M0-4.3/4.4 | `services/java/business-api/pom.xml`、`application.yml`、`DatabaseConfigurationValidator.java`、`DatabaseReadinessHealthIndicator.java`、`BusinessApiMySqlIntegrationProbe.java` |
| M0-4.5 | `db/migration/V1__verify_migration_pipeline.sql`、`application-migrate.yml`、`application-migrate-repair.yml`、`FlywayRepairRunner.java`、`DatabaseSchemaReadinessRunner.java` |
| M0-4.6 | `DatabaseReadinessHealthIndicator.java`、`RedisAvailabilityMonitor.java`、`application.yml`、M0-4.4 验收报告 |
| M0-4.7 | `scripts/db/backup-mysql.ps1`、`scripts/db/restore-mysql.ps1` |
| M0-5 | `compose.yaml`、`infra/redis/redis-start-secure.sh`、`application.yml`、`RedisInfrastructureProbe.java`、`RedisConfigurationValidator.java`、`scripts/integration/redis-cache.ps1` |
| M0-6 | `.env.example`、`.gitignore`、`scripts/check-mysql-secrets.ps1`、`scripts/check-runtime-secrets.ps1`、`ApplicationEnvironmentValidator.java`、`ConfigTree` Secret 挂载 |
| M0-7 | Gateway `TraceIdGlobalFilter.java`、Business API `TraceIdFilter.java`、ECS logging 配置、Prometheus 依赖与 `metrics` endpoint、AI Service `request_id.py`/`structured_logging.py`/`metrics.py` |
| Kind+Helm | `infra/kind/kind-config.yaml`、`infra/helm/ielts-platform/`、`scripts/kind/*` |
| M0-8 | `.github/workflows/ci.yml`、`scripts/ci-check.mjs`、`package.json` 脚本 |

---

## 3. 工具链与环境核查

| 工具 | 项目锁定版本 | 当前可用版本 | 结论 |
|---|---|---|---|
| Node.js | 24.19.0 | corepack/pnpm 环境报 22.23.4 | 不匹配；测试仍通过但有 engine 警告 |
| pnpm | 11.25.0 | `corepack pnpm --version`=11.25.0；PATH 中 `pnpm`=11.22.0 | 聚合 `ci:check` 因 PATH 中 11.22.0 失败 |
| Java | 21.0.4 | `JAVA_HOME=D:\JAVAJDK21`，显式版本 21.0.4；PATH 中 `java` 非 21 | Maven Wrapper 使用 JAVA_HOME，正常 |
| Maven Wrapper | 3.9.4 | 3.9.4 | 匹配 |
| Python | 3.12.16 | uv 与 `.venv` 均为 3.12.16 | 匹配；宿主 `python` 版本因 shell 而异 |
| uv | 0.13.12 | 0.13.12 | 匹配 |
| Docker | 未锁定具体小版本 | 29.9.3 | 可用 |
| kubectl | 未锁定 | client v1.36.1 | 可用 |
| Kind | 项目脚本锁定 v0.33.0 | v0.33.0 | 匹配 |
| Helm | 项目脚本锁定 v4.3.2 | v4.3.2 | 匹配 |

说明：未安装、升级或降级任何工具；通过 `corepack`、显式 `JAVA_HOME`、项目 `.venv` 和项目工具目录使用已存在环境。

---

## 4. 本次实际执行的测试命令、退出码与结果

### 4.1 Web

| 命令 | 退出码 | 结果 |
|---|---:|---|
| `corepack pnpm install --frozen-lockfile --offline --ignore-scripts --reporter=append-only` | 0 | 锁文件一致；`Already up to date`；Node engine 警告 |
| `corepack pnpm --filter @ielts/web typecheck` | 0 | 通过 |
| `corepack pnpm --filter @ielts/web lint` | 0 | 通过 |
| `corepack pnpm --filter @ielts/web format:check` | 0 | 通过 |
| `corepack pnpm --filter @ielts/web test` | 0 | 2/2 通过 |
| `corepack pnpm --filter @ielts/web exec vite build --outDir ../../tmp/web-build-verify --emptyOutDir` | 0 | 构建成功 |

构建产物位置：`E:\桌面\ielts-platform\tmp\web-build-verify`（未覆盖原 `apps/web/dist`）。

### 4.2 Java

| 命令 | 退出码 | 结果 |
|---|---:|---|
| `JAVA_HOME=/d/JAVAJDK21 services/java/mvnw.cmd -version` | 0 | Maven 3.9.4，Java 21.0.4 |
| `JAVA_HOME=/d/JAVAJDK21 services/java/mvnw.cmd -B -f services/java/pom.xml test` | 1 | Gateway 9/9、DB validator 6/6 通过；`HealthControllerTest` 12 errors，根因 Mockito MockMaker 无法 self-attach |
| `... test -DargLine="-Djdk.attach.allowAttachSelf=true -XX:+EnableDynamicAgentLoading"` | 0 | Gateway 9/9、Business API 18/18，总计 27/27 通过 |
| `... verify -DargLine="-Djdk.attach.allowAttachSelf=true -XX:+EnableDynamicAgentLoading"` | 0 | BUILD SUCCESS，27/27 通过 |

结论：应用测试本身通过；默认命令在当前沙箱受 Mockito self-attach 限制，需 JVM 开关。该开关未写入项目配置。

### 4.3 Python

| 命令 | 退出码 | 结果 |
|---|---:|---|
| `uv run --frozen pytest` | 0 | 13 passed，1 deprecation warning |
| `uv run --frozen ruff check .` | 0 | All checks passed |
| `uv run --frozen ruff format --check .` | 0 | 12 files already formatted |
| `uv run --frozen mypy src` | 0 | 8 source files, no issues |

### 4.4 OpenAPI

| 命令 | 退出码 | 结果 |
|---|---:|---|
| `corepack pnpm check:openapi` | 0 | `platform.yaml` valid |

### 4.5 聚合 CI 模拟

| 命令 | 退出码 | 结果 |
|---|---:|---|
| `corepack pnpm ci:check` | 1 | Web 阶段失败：内部脚本调用 PATH 中 pnpm 11.22.0，与项目 11.25.0 不匹配 |
| `corepack pnpm check:web` | 1 | 同上，确认是 pnpm shim 问题，不是 Web 代码问题 |

说明：四个分项检查分别通过；聚合脚本在当前宿主环境因 pnpm 版本解析失败。

### 4.6 Docker Compose

| 检查 | 退出码 | 结果 |
|---|---:|---|
| `docker compose -f compose.yaml config --quiet` | 0 | 配置有效 |
| `docker compose config --services` | 0 | 7 个服务：mysql, db-migrate, redis, business-api, api-gateway, web, ai-service |
| `docker port <mysql容器>` | 0 | 无输出，MySQL 未发布宿主机端口 |
| Business API 解析 `mysql` | 0 | 成功 |
| Gateway / Web / AI Service 解析 `mysql` | 2 | 均失败，网络隔离符合预期 |
| Redis `PING` | 0 | PONG |
| MySQL `SELECT 1` | 0 | 返回 1 |
| `curl http://localhost:5173/api/v1/health` | 0 | HTTP 200，`X-Request-Id: verify-123` |
| AI Service readiness | 0 | `{"status":"UP","service":"ai-service"}` |

### 4.7 Kind + Helm

| 检查 | 退出码 | 结果 |
|---|---:|---|
| `kubectl -n ielts-platform get deployments,statefulsets,services,jobs` | 0 | 4 Deployment、2 StatefulSet、5 Service、1 Job；全部 Ready/Complete |
| `kubectl -n ielts-platform get pods` | 0 | 6 个应用 Pod `1/1 Running`；`db-migrate` Completed |
| Helm list/status | 0 | release `ielts-platform`，namespace `ielts-platform`，revision 1，status `deployed` |
| 集群内 `wget http://api-gateway:8080/api/v1/health` | 0 | HTTP 200，traceId 透传 |
| 宿主机 `localhost:30080` | 7 | 连接失败；Kind 实际映射为 `127.0.0.1:15173->30080` |
| `curl http://127.0.0.1:15173/api/v1/health` | 0 | HTTP 200，`X-Request-Id` 透传 |

结论：Kind + Helm 部署链路本身通过；之前记录的“宿主机 30080 不通”是端口映射认知问题，不是应用故障。

### 4.8 备份恢复

| 检查 | 退出码 | 结果 |
|---|---:|---|
| `powershell.exe -File scripts/db/backup-mysql.ps1` | 1 | `mysqldump failed with exit code 1: no configuration file provided: not found`；脚本清理了失败文件，`backups/` 为空 |
| 等价直接 `mysqldump ... > /dev/null` | 0 | 直接调用成功，说明数据库可备份；脚本参数传递存在缺陷 |
| `restore-mysql.ps1` | 未执行 | 会创建 `ielts_platform_restore_test` 数据库，属于数据库写操作；未授权，标记 BLOCKED |

### 4.9 安全与 Secret

| 检查 | 结果 |
|---|---|
| `scripts/security/check-secret-leaks.ps1` | PASS，退出码 0；Secret 未在 Compose 日志或镜像元数据中发现 |
| 在项目文本中搜索四个 Secret 值（排除 `secrets/`） | 4 个 Secret 均 0 匹配 |
| `secrets/` 文件权限 | 四个文件均为 `-rw-r--r--`（0644），高于设计建议的 0600/ACL |
| MySQL grants | `ielts_app` 仅 DML；`ielts_migrator` 有 DML/DDL；无 `root@%` |
| Redis 网络与持久化 | Compose 中 `cache-network` internal=true，`redis-data` volume，Secret 文件挂载 |
| Docker Volume | `ielts-platform_mysql-data`、`ielts-platform_redis-data` 均存在 |
| Flyway 历史 | `ielts_platform.flyway_schema_history` 有 V1 成功记录（installed_on 2026-12-05 03:28:14） |

### 4.10 本次测试产生的产物位置

| 产物 | 位置 | 说明 |
|---|---|---|
| Web 构建输出 | `E:\桌面\ielts-platform\tmp\web-build-verify` | 未覆盖原 `apps/web/dist` |
| Java 编译/测试输出 | `services/java/*/target/` | Maven 常规输出，已被 `.gitignore` 忽略 |
| Java 失败诊断日志 | `services/java/api-gateway/hs_err_pid*.log`、`services/java/business-api/hs_err_pid*.log`、`replay_pid*.log` | 来自默认 `mvnw test` 的 Mockito self-attach 失败，非应用崩溃 |
| Python 测试缓存 | `services/ai-service/.pytest_cache/`、`services/ai-service/.mypy_cache/` | 已被 `.gitignore` 忽略 |
| 报告文件 | `docs/milestones/M0-implementation-verification-report.md` | 本次交付物 |

---

## 5. 未通过的测试

1. `corepack pnpm ci:check`：退出码 1，内部 `pnpm` 解析到 11.22.0，与项目 11.25.0 不一致。
2. `corepack pnpm check:web`：同上。
3. 默认 `mvnw test`：退出码 1，`HealthControllerTest` 12 errors，Mockito MockMaker self-attach 失败。
4. `backup-mysql.ps1`：退出码 1，mysqldump 参数传递或运行环境问题。
5. 宿主机 `localhost:30080`：退出码 7，Kind 实际映射端口为 15173；改用正确端口后通过。

---

## 6. 未覆盖的验收条件

- M0-4.3：写数据 → 重启 MySQL → 复读数据的持久化演练未重新执行。
- M0-4.5：Flyway 迁移失败路径、repair 流程、重复启动幂等未执行。
- M0-4.6：连接池异常、初始化失败日志、日志脱敏未逐项验证。
- M0-4.7：备份文件 SHA256 生成、恢复至隔离库、恢复后数据完整性未验证。
- M0-5：缓存 TTL、失效、穿透/击穿/雪崩、Redis 降级未验证。
- M0-6：development/test/production 配置隔离与生产配置清单未完成。
- M0-7：跨服务日志关联端到端验证未执行；监控后端未定。
- M0-8：镜像构建检查、依赖安全扫描、镜像安全扫描、构建产物管理、版本/Tag 规范、远端 GitHub Actions 均未验证。
- Kind/Helm：升级、回滚、卸载脚本未实际执行；是否纳入 M0 未裁决。

---

## 7. 安全风险

1. `secrets/` 下四个文件权限为 0644；在多用户宿主机上存在被其他本地用户读取的风险（设计建议 0600/ACL）。
2. MySQL healthcheck 与初始化脚本使用 `MYSQL_PWD` 传递 Secret；当前未泄露，但生产环境应改用更受控凭据注入。
3. 备份脚本失败时会删除失败文件，当前无备份产物；恢复演练缺乏隔离库证据。
4. Git 无 commit、无 remote，所有文件未跟踪；无法追溯改动和回滚。
5. `docs/milestones/新建 文本文档.txt` 文件名异常，内容为 M0-4.1 设计；`tmp/`、`helm-template.out`、`backups/` 存在临时/空产物。
6. 宿主 PATH 中 Java/pnpm/Python 版本混乱，可能导致本地检查结果不可复现；项目锁文件本身未被修改。

---

## 8. 需要用户决定的事项

1. 是否授权 Git 首次提交、添加 remote 与 push，以建立版本基线和远端 CI 验证条件。
2. Kind + Helm 是否正式纳入 M0 验收范围。
3. M0-4.7 恢复演练是否允许创建隔离临时数据库并执行恢复；若不允许，保持 BLOCKED。
4. M0-7 监控后端选型：OpenTelemetry + Prometheus/Grafana/Loki，或阿里云托管方案。
5. M0-7 是否要求实现 Business API ↔ AI Service 的调用日志关联，还是仅保留未来边界。
6. 是否接受通过 JVM 开关绕过当前沙箱 Mockito self-attach 限制，作为本地测试标准方式；若不接受，需另行确定测试运行环境。
7. 是否将宿主 Node/PATH 工具链对齐到项目锁定版本，以消除 engine 警告和 `ci:check` 失败。

---

## 9. M0-8 CI/CD 三层状态区分

| 层级 | 状态 | 证据 |
|---|---|---|
| 工作流文件存在 | 已存在 | `.github/workflows/ci.yml` 含 Web、Java、Python、OpenAPI 四个 Job；无镜像构建、安全扫描、产物上传 |
| 本地模拟执行 | 分项通过，聚合失败 | Web/Java/Python/OpenAPI 分项本次通过；`ci:check` 因 pnpm shim 失败；Java 默认命令因 Mockito 失败 |
| GitHub Actions 远端实际运行 | 未验证 / 待授权 | 仓库 0 commit、0 remote；未执行 Git 写操作 |

---

## 10. 推荐的后续执行顺序

1. 用户裁决 Git 基线授权：首次 commit、remote、push；此前不验证远端 CI。
2. 对齐宿主工具链或明确使用 `corepack pnpm` + `JAVA_HOME` + `.venv` 的测试命令规范。
3. 修复聚合 `ci:check` 的 pnpm 调用问题（环境/脚本层面），使其可重复执行。
4. 修复 `backup-mysql.ps1` 的参数传递问题，再执行备份生成与 SHA256 校验；恢复演练仅在用户授权隔离库后执行。
5. 补 M0-4.5/4.6/4.7/4.8 的正式验收报告，逐项标记 VERIFIED/ACCEPTED。
6. 裁决 Kind/Helm 范围，验证升级、回滚、卸载脚本。
7. 输出 M0 综合验收报告，再进入 M1；本次不进入 M1。

---

## 11. 阶段归类总结

### 已经可以提交正式验收的阶段

- M0-1、M0-2、M0-3
- M0-4.2.1、M0-4.2.2
- M0-4.4、M0-4.5
- Kind + 最小 Helm（范围裁决后）

### 已实施但仍需验证的阶段

- M0-4.1、M0-4.3、M0-4.6
- M0-5 Redis
- M0-6 配置与 Secret
- M0-7 日志、追踪与监控

### 确实缺少实现或证据的阶段

- M0-4.7：备份脚本当前失败，恢复演练无证据
- M0-8：镜像构建、安全扫描、产物管理、版本规范、远端 CI

### 当前阻塞 M0 完成的所有问题

1. Git 无基线，远端 CI 无法验证。
2. 聚合 `ci:check` 在当前环境失败。
3. Java 默认测试命令受 Mockito self-attach 限制。
4. 备份脚本运行失败。
5. 恢复演练未授权且无证据。
6. 多项正式验收报告缺失。
7. Kind/Helm 范围、监控后端、Java↔AI 日志关联边界待用户裁决。
8. Secret 文件权限与临时/异常命名文件需要治理。

**本报告不自行将任何阶段标记为 VERIFIED 或 ACCEPTED；最终状态由用户审核决定。**
