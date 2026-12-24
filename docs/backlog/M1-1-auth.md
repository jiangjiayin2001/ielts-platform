# M1-1 认证与个人空间 — 可执行任务卡

> 目标：完成“注册 → 登录 → 刷新 → 登出 → 读取个人资料”的最小闭环，并建立后续所有业务切片的工程范式。
> 依据：`docs/02-PRD.md`、`docs/04-DATABASE-DESIGN.md`、`docs/05-API-CONTRACTS.md`、`docs/06-SECURITY.md`、`docs/11-ROADMAP.md` M1。

## 本切片明确不做

- 邮箱验证、找回密码、OAuth 第三方登录、MFA。
- 机构邀请、班级、教师端。
- 头像上传、OSS。
- 前端 UI 组件库替换（先用现有 CSS 体系）。

## 依赖图

```text
T00 环境基线
 └─ T01 契约冻结
     ├─ T02 迁移 ─ T03 统一响应 ─ T04 安全/JWT ─ T07 认证接口
     ├─ T05 前端基建 ─ T06 登录注册页 ─ T08 仪表盘
     └─ T09 契约/越权测试（依赖 T07、T06）
                        └─ T10 E2E 冒烟 + 文档
```

## 迁移版本分配

| 任务 | 版本号 | 文件 |
|---|---|---|
| T02 | V10 | `V10__identity_and_tenant.sql` |
| 后续 M1-2 | V11–V19 | 资料、权限、审计扩展 |
| 禁止占用 | V1–V9、V20+ | — |

---

## T00 — 环境与基线对齐

- 车道：L1（主控执行）
- 依赖：无
- 写权限：仓库根配置（仅 L1）

**要做的事**

1. 确认工具链：Node 24.19.0、pnpm 11.25.0、JDK 21.0.4（`JAVA_HOME=D:\JAVAJDK21` 已正确）、uv 0.13.12、Docker 29.x。
2. 处理工作区未提交文件（`docs/milestones/` 下 2 个报告、1 个脚本、1 个删除），提交或 stash，保证 `git status` 干净。
3. 跑通 `corepack pnpm ci:check`。
4. 记录基线耗时，作为后续门禁参考。

**验收标准**

- `corepack pnpm ci:check` exit 0，四段全 PASS。
- `git status --short` 无非预期条目。
- 本机 `java -version` 若仍指向 1.8，说明“Maven 用 JAVA_HOME 21，不影响构建”，但要在 README 备注。

**必跑命令**

```powershell
node --version
corepack pnpm --version
.\services\java\mvnw.cmd -version
uv --version
docker version
corepack pnpm ci:check
```

---

## T01 — 契约冻结：认证与个人空间

- 车道：C（A1 架构）
- 依赖：T00
- 写权限：`contracts/openapi/platform.yaml`、`docs/05-API-CONTRACTS.md`、`docs/adr/0003-auth-token-strategy.md`

**接口清单**

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/v1/auth/register` | 邮箱+密码+昵称；自动创建个人空间租户 |
| POST | `/api/v1/auth/login` | 返回 accessToken + refreshToken |
| POST | `/api/v1/auth/refresh` | 刷新令牌轮换 |
| POST | `/api/v1/auth/logout` | 撤销当前 refresh token |
| GET | `/api/v1/me` | 当前用户 + 个人空间 + 角色 |

**错误码（必须固定）**

`VALIDATION_ERROR`、`EMAIL_ALREADY_EXISTS`、`INVALID_CREDENTIALS`、`UNAUTHORIZED`、`TOKEN_EXPIRED`、`TOKEN_REVOKED`、`RATE_LIMITED`、`INTERNAL_ERROR`

**令牌策略（写进 ADR 0003）**

- access token：JWT，15 分钟，HS256/RS256 二选一并说明理由。
- refresh token：不透明随机串，30 天，服务端只存 SHA-256 哈希，可撤销、可轮换、复用检测。
- 密码：BCrypt cost ≥ 12。
- 注册事务：`users` + `user_profiles` + `tenants(type=PERSONAL)` + `tenant_memberships` + 默认 `OWNER` 角色。

**验收标准**

- `corepack pnpm check:openapi` 通过。
- 每个接口有成功响应、错误响应、字段类型、必填、长度限制、示例。
- 统一响应 `{ data, meta.traceId }`，错误 `{ error: { code, message, details, traceId } }`。
- ADR 里写清“为什么 refresh 用不透明串而不是 JWT”。

---

## T02 — 数据库迁移：身份与租户

- 车道：A（W1 后端）
- 依赖：T01
- 写权限：`services/java/business-api/src/main/resources/db/migration/V10__identity_and_tenant.sql`
- 禁止：改 `application.yml`、改已有 V1

**表清单（最小集）**

| 表 | 关键字段 |
|---|---|
| `users` | `id CHAR(36) PK`、`email VARCHAR(255) UNIQUE`、`password_hash VARCHAR(100)`、`status VARCHAR(20)`、`created_at`、`updated_at` |
| `user_profiles` | `user_id PK/FK`、`display_name`、`timezone`、`locale` |
| `tenants` | `id`、`name`、`type ENUM('PERSONAL','ORG')`、`status`、`created_at` |
| `tenant_memberships` | `id`、`tenant_id`、`user_id`、`status`、`joined_at`；`UNIQUE(tenant_id,user_id)` |
| `roles` | `id`、`tenant_id`、`code`、`name`；`UNIQUE(tenant_id,code)` |
| `permissions` | `id`、`code UNIQUE`、`description` |
| `role_permissions` | `role_id`、`permission_id`；联合主键 |
| `membership_roles` | `membership_id`、`role_id`；联合主键 |
| `refresh_tokens` | `id`、`user_id`、`token_hash CHAR(64) UNIQUE`、`expires_at`、`revoked_at`、`replaced_by`、`created_at` |
| `audit_logs` | `id`、`tenant_id`、`actor_user_id`、`action`、`resource_type`、`resource_id`、`result`、`trace_id`、`created_at` |

**要求**

- InnoDB、`utf8mb4_0900_ai_ci`、时间列 `DATETIME(3)` 存 UTC。
- 索引：`tenant_memberships(user_id)`、`refresh_tokens(user_id, expires_at)`、`audit_logs(tenant_id, created_at)`。
- 不建触发器、不写业务数据（种子角色由应用初始化或独立迁移 V11 处理）。
- 空库可从头执行；重复执行由 Flyway 版本控制保证幂等。

**验收标准**

- 在干净 MySQL Volume 上 `db-migrate` 成功，`flyway_schema_history` 有 V10。
- `SHOW TABLES` 含全部 10 张表。
- 迁移失败时不留下半张表（DDL 单文件顺序明确）。

**必跑命令**

```powershell
docker compose up -d mysql
docker compose run --rm db-migrate
docker compose exec -T mysql mysql -u root -p"$(Get-Content secrets/mysql_root_password)" -e "USE ielts_platform; SHOW TABLES;"
```

---

## T03 — 统一响应与全局异常

- 车道：A（W1）
- 依赖：T02
- 写权限：`business/web/**`、`business/common/**` 及对应测试

**要求**

- `ApiResponse<T>`：`data` + `meta.traceId`。
- `ApiError`：`code`、`message`、`details`、`traceId`。
- `@RestControllerAdvice` 处理：参数校验、`MethodArgumentNotValidException`、404、405、未捕获异常。
- traceId 来自 MDC（现有 `TraceIdFilter`），不得由客户端伪造。
- 错误 message 面向用户、可本地化；不得含 SQL、类名、堆栈。
- 现有 `/api/v1/health` 响应结构保持不变（避免破坏 M0 验收）。

**验收标准**

- 校验失败返回 400 + `VALIDATION_ERROR` + 字段级 `details`。
- 未知异常返回 500 + `INTERNAL_ERROR`，日志有 traceId，响应无堆栈。
- MockMvc 测试覆盖以上 3 类。

**必跑命令**

```powershell
.\services\java\mvnw.cmd -B -f services\java\pom.xml verify
```

---

## T04 — 安全基座与 JWT

- 车道：A（W1）
- 依赖：T03
- 写权限：`business/config/SecurityConfig.java`、`business/identity/security/**` 及测试
- 共享文件请求：`services/java/business-api/pom.xml` 增加 `spring-boot-starter-security`、JWT 库（由 L1 执行）

**要求**

- 无状态 SecurityFilterChain：**精确放行** `GET /api/v1/health`、`/actuator/health/**`、`POST /api/v1/auth/register`、`POST /api/v1/auth/login`、`POST /api/v1/auth/refresh`；其余（含 `POST /api/v1/auth/logout`、`GET /api/v1/me`）需认证。**禁止** `permitAll("/api/v1/auth/**")`（决策见 `collab/01-决策台账.md` D11）。
- `OncePerRequestFilter` 解析 Bearer，校验签名/过期，写入 `SecurityContext`。
- 401/403 输出统一 `ApiError`，不重定向、不返回 HTML。
- `PasswordEncoder` = BCrypt(cost 12)。
- CSRF 关闭（纯 Token API），CORS 仅开发环境允许 `http://localhost:5173`。
- 不在日志打印 token、密码。

**验收标准**

- 无 token 访问 `/api/v1/me` → 401 + `UNAUTHORIZED`。
- 过期 token → 401 + `TOKEN_EXPIRED`。
- 合法 token → 进入 controller 且能取到 userId。
- 单元测试覆盖 filter 的 4 种分支。

---

## T05 — 前端基建：路由 / 状态 / 请求层

- 车道：B（W2）
- 依赖：T01
- 写权限：`apps/web/src/**`、`apps/web/tests/**`
- 共享文件请求：`apps/web/package.json` 增加 `vue-router`、`pinia`（L1 执行并更新锁文件）

**要求**

- 目录：`router/`、`stores/`、`lib/api/`、`views/`、`layouts/`、`components/`。
- `lib/api/client.ts`：baseURL `/api/v1`、注入 Bearer、统一解析 `{data,error}`、401 清理登录态并跳 `/login`、网络错误归一化。
- 路由：`/login`、`/register`、`/app`（需登录）、`/` 重定向。
- 路由守卫：未登录访问 `/app` → `/login`；已登录访问 `/login` → `/app`。
- Pinia `authStore`：token 持久化（localStorage，注明 XSS 风险与后续 HttpOnly Cookie 方案）、user、login/logout/refresh。
- 保留现有首页视觉，改为公开落地页或直接重定向，二选一并说明。

**验收标准**

- `corepack pnpm check:web` 通过。
- 守卫、401 跳转、token 注入有单元测试。
- 不引入 UI 组件库。

---

## T06 — 登录页与注册页

- 车道：B（W2）
- 依赖：T05
- 写权限：`apps/web/src/views/**`、`components/**`、`tests/**`

**要求**

- 字段校验：邮箱格式、密码 ≥ 8 位且含字母数字、昵称 1–30 字。
- 提交中禁用按钮、显示 loading；错误按 `error.code` 映射为中文提示。
- 成功后写入 authStore 并跳 `/app`。
- 键盘可操作、`aria-invalid`、错误文案与输入框关联。
- 不展示后端原始 message。

**验收标准**

- 空表单、非法邮箱、短密码、重复邮箱、错误密码各有测试。
- 提交成功跳转有测试。
- 无 console 报错。

---

## T07 — 认证接口实现

- 车道：A（W1）
- 依赖：T04
- 写权限：`business/identity/**` 及测试
- 共享文件请求：`application.yml` 增加 JWT 配置项（L1 执行，密钥走环境变量/Secret）

**要求**

- `register`：事务内创建 user/profile/tenant/membership/role；邮箱唯一冲突返回 `EMAIL_ALREADY_EXISTS`。
- `login`：BCrypt 校验；失败统一 `INVALID_CREDENTIALS`（不区分邮箱不存在/密码错）。
- `refresh`：校验哈希、过期、撤销；轮换新 refresh，旧 token 标记 `replaced_by`；检测复用 → 撤销全家族并返回 `TOKEN_REVOKED`。
- `logout`：撤销当前 refresh；幂等。
- `me`：返回 id、email、displayName、personalTenantId、roles。
- 限流：登录/注册按 IP+邮箱，Redis 计数，超限 `RATE_LIMITED`；Redis 不可用时降级放行并记录告警（说明取舍）。
- 审计：注册、登录失败、令牌复用写 `audit_logs`。

**验收标准**

- MockMvc 覆盖 5 个接口的成功与主要失败分支。
- 1 个 Testcontainers 集成测试：注册 → 登录 → me → refresh → 旧 refresh 复用被拒。
- 响应结构与 T01 契约逐字段一致。
- 并发同一邮箱注册只成功一次（唯一索引兜底）。

---

## T08 — 学习仪表盘（接 `/me`）

- 车道：B（W2）
- 依赖：T06、T07
- 写权限：`apps/web/src/views/Dashboard*`、`stores/**`、`tests/**`

**要求**

- 登录后展示昵称、邮箱、个人空间、角色。
- 学习目标区域先做空状态 + “即将上线”，不伪造数据。
- 退出登录可用，清 token 回 `/login`。
- 骨架屏 / 加载态 / 错误重试。

**验收标准**

- `/me` 成功、401、网络错误三种状态有测试。
- 退出后刷新页面仍停留在 `/login`。

---

## T09 — 契约测试与越权测试

- 车道：C（Q1）
- 依赖：T06、T07
- 写权限：`**/src/test/**`、`scripts/e2e/**`

**要求**

- 用 OpenAPI 校验关键响应的 JSON Schema（至少 register/login/me/错误结构）。
- 未登录访问受保护接口 → 401。
- A 用户 token 读取 B 用户资源 → 404/403（不能泄露存在性）。
- 重复注册、错误密码、过期 token、刷新复用各 1 条。
- 测试不得只断言状态码，必须断言 `error.code` 与关键字段。

**验收标准**

- 新增测试全部通过，且能在 CI 的 Java job 中运行。
- 输出一份“覆盖矩阵”：接口 × 场景 × 结果。

---

## T10 — E2E 冒烟与文档

- 车道：C（D1）
- 依赖：T07、T08
- 写权限：`scripts/e2e/**`、`README.md`、`docs/07-DEV-ENVIRONMENT.md`

**要求**

- `scripts/e2e/smoke-auth.ps1`：经 `http://localhost:5173/api` 完成注册 → 登录 → me → 登出；输出每步状态码与 traceId。
- 脚本可重复执行（随机邮箱），失败时打印响应体。
- README 增加“M1 认证切片”章节：启动顺序、验证命令、常见错误。
- 更新 `docs/backlog/board.md` 状态。

**验收标准**

- `docker compose up -d --wait` 后脚本一次通过。
- 文档步骤从零可复现。
- 不写入真实个人信息（用 `smoke+<timestamp>@example.com`）。

---

## 任务完成后的验收口径（给你看的一句话版）

> 打开 `http://localhost:5173`，注册一个新账号，自动进入仪表盘，看到自己的昵称；刷新页面仍登录；退出后无法访问 `/app`；用错误密码登录提示“邮箱或密码错误”；同一邮箱重复注册提示“已注册”。

这条走通，M1-1 才算完成。
