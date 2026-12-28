# ADR 0003 — 认证令牌策略

- 状态：Accepted
- 日期：2026-12-24
- 决策人：L1（豆包，总调度/验收）；外部架构复核：ChatGPT；执行：A1 架构（T01）
- 相关模块：Web、API Gateway、Business API、MySQL、CI/CD
- 关联契约：`contracts/openapi/platform.yaml`、`docs/05-API-CONTRACTS.md`
- 对应任务：`docs/backlog/M1-1-auth.md` T01

## 背景（Context）

M1-1 需要冻结「注册 → 登录 → 刷新 → 登出 → 读取个人资料」的 API 契约，为 T02–T10 提供不可返工的令牌与密码基线。当前仓库处于 M0 工程底座，尚无任何认证代码、用户表、JWT 依赖或密钥配置项；`docs/06-SECURITY.md` 要求默认拒绝、服务端逐接口鉴权、不在日志泄露密钥与令牌，并且不得把网页版免费 AI 能力或明文凭据引入产品链路。

设计约束来自单人与小团队协作、免费资源优先、网关与业务 API 同源部署的实际拓扑：既需要无状态短效 access token 降低数据库读压力，又需要可即时撤销、可检测盗用的 refresh 机制，同时不能引入超出当前基础设施的密钥分发与运维成本。

## 决策（Decision）

1. **access token 采用 JWT，HS256，有效期 15 分钟（900 秒）。** 固定声明：`sub`=userId、`tid`=tenantId、`jti`、`iat`、`exp`、`iss`=`ielts-platform`、`aud`=`ielts-web`。签名密钥通过环境变量/Secret 注入，不入库、不进日志。
   - **选择 HS256 的三条理由**：
     1. API Gateway 与 Business API 同源部署在同一信任边界，无需非对称密钥分发与证书轮换体系；
     2. 单人主导的小团队管理一个对称密钥的成本最低，减少密钥保管与轮转失误面；
     3. 15 分钟短效 access token 配合可撤销、可轮换的 refresh token 已满足当前威胁模型，无需以非对称签名换取额外安全收益。
   - **何时改 RS256（未来演进触发条件）**：当 API Gateway 与业务服务拆分为独立信任边界、且验证方不得持有签名私钥时（例如引入第三方验证方、跨组织网关或独立边缘验签服务），切换为 RS256 并单独评审公钥分发与吊销策略。

2. **refresh token 采用不透明随机串，而非 JWT。** 生成方式为 32 字节 `SecureRandom` → Base64URL（无填充，43 字符），有效期 30 天；服务端**只存 SHA-256 hex**，明文仅在签发响应中出现一次；refresh/logout 的 token 一律放 JSON body，不放 URL，避免被访问日志、代理日志与浏览器历史泄露。
   - **为什么不用 JWT 做 refresh**：
     - **可即时撤销**：服务端持有 `refresh_tokens` 行（含 `revoked_at`、`replaced_by`、`family_id`），登出、轮换与复用检测可立即生效；JWT refresh 自包含且无状态，无法真正撤销，只能依赖额外黑名单，退化为有状态设计却仍背负密钥与声明膨胀。
     - **无密钥泄露面**：不透明串不携带 `sub`/`tid`/权限等声明，也不由签名密钥生成，泄露一个 refresh token 不会暴露任何令牌签名密钥或用户结构信息。
     - **可只存哈希**：数据库仅保存 SHA-256 hex，即使 `refresh_tokens` 表被拖库也不能直接重放令牌。
     - **便于复用检测**：基于 `token_hash` 唯一索引即可精确判定「已作废/已轮换令牌被再次使用」，无需解析 JWT 或比对 jti 黑名单。

3. **轮换与复用检测策略**：每次 `POST /api/v1/auth/refresh` 都作废旧 refresh token（写 `revoked_at` 与 `replaced_by`），签发新 access + refresh token；同一条续期链共享 `familyId`。已作废或已轮换的 refresh token 再次出现即判定为复用（可能意味着令牌被盗用），**撤销整个 family 的全部 token**，并返回 `TOKEN_REVOKED`；复用事件写入 `audit_logs`。`POST /api/v1/auth/logout` 撤销所提交 refresh token 所在的整个 family，且幂等：重复登出仍返回 `204`，不得返回 `401`。

4. **密码策略**：BCrypt，cost = 12；新密码规则为 8–20 位且同时包含大小写字母、数字和英文符号，登录仍接受最长 72 字节的历史密码；禁止明文存储、禁止任何可逆加密存储。登录时邮箱不存在与密码错误必须返回同一状态码、同一 `error.code`（`INVALID_CREDENTIALS`）与同一文案，防止账号枚举。

5. **传输与契约**：认证接口全部使用 `POST` + JSON body；成功信封 `{ data, meta: { traceId } }`，错误信封 `{ error: { code, message, details, traceId } }`；时间一律 RFC 3339 UTC 字符串，ID 一律 UUID v4；响应带 `X-Request-Id`（与 M0 health 一致），新增接口另带 `X-Trace-Id`、`Cache-Control: no-store`，429 带 `Retry-After`。固定错误码见 `docs/05-API-CONTRACTS.md` 第 3.1 节。

6. **注册事务**：在单个事务内创建 `users`、`user_profiles`、`tenants(type=PERSONAL)`、`tenant_memberships` 与默认 `OWNER` 角色，并签发首对 access/refresh token。

## 实现约束（不可协商）

以下 6 条为 T02–T10 实现期必须满足的硬约束，不得以降低实现复杂度为由绕开：

1. **原子消费**：refresh 轮换必须以单条条件更新保证单次消费，SQL 形态为 `UPDATE refresh_tokens SET revoked_at=?, replaced_by=? WHERE token_hash=? AND revoked_at IS NULL`；受影响行数为 0 即判定复用/并发，进入整族撤销，不得以「先查后改」的非原子方式实现。
2. **logout 归属校验**：提交的 `refreshToken` 必须属于 access token 的 `sub`（即当前认证用户）；不匹配返回 `UNAUTHORIZED`，且不得透露该 token 是否存在或属于谁。
3. **密码长度**：`>72` 字节直接拒绝（`VALIDATION_ERROR`），不得静默截断；`<8` 字节同样拒绝（BCrypt 自身截断行为不得成为安全缺口）。
4. **注册唯一冲突**：`users.email` 唯一索引冲突时回滚整个注册事务并返回 `409 EMAIL_ALREADY_EXISTS`；重试不得产生半成品租户或悬空成员关系。
5. **权限来源**：`permissions` **不写入 JWT**；`GET /api/v1/me` 每次实时查库解析权限，避免权限变更后旧 token 继续放行。
6. **密钥多实例一致性**：所有实例必须从同一 Secret 读取同一把 HS256 密钥，轮换走双密钥并行验证窗口，禁止各实例自行生成或各自缓存不同密钥。

## 失败模式与影响（Failure Modes & Consequences）

| 失败模式 | 处置与影响 |
|---|---|
| **HS256 签名密钥轮换/泄露** | 密钥只从 Secret/环境变量读取。常规轮换采用「双密钥并行验证窗口」：新密钥签发、旧密钥在窗口内仅验签，窗口不超过 access token 有效期 15 分钟加时钟偏移容忍；窗口结束后旧密钥彻底移除。若怀疑泄露，立即轮换密钥，无状态 access token 的最长暴露窗口为 15 分钟；refresh token 不依赖签名密钥、不受影响，但应结合 `audit_logs` 评估是否整族撤销。 |
| **时钟偏移** | 校验 `exp`/`iat` 时容忍 **≤60 秒**时钟偏移（即 `exp + 60s` 之后才判过期，`iat` 允许未来 60 秒内）；超出容忍范围按 `TOKEN_EXPIRED` 或 `UNAUTHORIZED` 拒绝。容器与宿主机须保持 NTP/UTC 同步。 |
| **Redis 未就绪** | **本期以 MySQL 持久化 refresh，不引入 Redis 依赖**：refresh 的哈希比对、轮换、撤销与复用检测全部在 MySQL 事务内完成，不因 Redis 故障而失效。T07 的登录/注册限流可选基于 Redis 计数；当 Redis 不可用时降级放行并记录告警，避免限流组件反成登录单点（权衡：短暂失去暴力破解节流，由审计日志与后续限流加固补偿）。 |
| **refresh token 表损坏或丢失** | 所有有效会话失效，用户需重新登录；可通过备份恢复，但已签发 access token 在剩余有效期内仍被验签通过，因此密钥轮换与会话撤销需配合审计。 |
| **并发重复 refresh** | 以 `token_hash` 唯一索引与事务行锁保证同一旧 token 只能成功轮换一次；随之而来的第二次请求按复用检测撤销整个 family，客户端需重新登录。 |

其他影响：

- 正面影响：认证链路无额外密钥基础设施投入；refresh 可即时撤销与整族封禁；数据库泄露不直接泄露可用令牌；本地到 Kind/ACK 的部署路径一致。
- 负面影响：每次 refresh 需读写 MySQL；access token 无法逐条即时撤销（最长 15 分钟）；需维护 `refresh_tokens` 与 `audit_logs` 的清理策略。
- 迁移/兼容性：当前无认证代码与用户表，无历史数据迁移成本；T02 的 `V10__identity_and_tenant.sql` 与本策略一一对应。
- 安全/隐私：日志禁止输出密码、明文 token 与签名密钥；`error.message` 不得包含 SQL、类名、堆栈或敏感数据。
- 运维成本：需为签名密钥配置 Secret 注入与轮换流程，并监控 `TOKEN_REVOKED` 激增（复用攻击信号）与 `RATE_LIMITED` 指标。

## 候选方案与被否决备选（Alternatives）

### 方案 A：Session Cookie（服务端会话 + Cookie）

- 可实现即时撤销，但引入服务端会话存储与 sticky session/共享会话问题，与当前无状态 API Gateway 及前后端分离部署范式不符；还须额外处理 CSRF、SameSite 与跨环境 Cookie 域配置。因此否决。

### 方案 B：JWT refresh token

- 看似无状态、实现简单，但**无法真正撤销**：令牌一旦签发，在 30 天有效期内始终可通过签名校验；要实现登出与复用检测必须另建黑名单/版本号表，最终仍变成有状态设计，却额外承担 refresh 令牌体积、密钥暴露面与声明泄露风险。因此否决。

### 方案 C：RS256 access token

- 支持验证方不持有私钥，但涉及非对称密钥对生成、分发、公钥轮换与证书/密钥管理；在网关与业务 API 同源部署的当前信任边界下收益不足、运维成本偏高。本期否决；触发条件见「决策」第 1 条的未来演进。

### 方案 D：无状态登出（仅客户端丢弃 access token）

- 不撤销服务端 refresh token，若 refresh 或 access token 已泄露，攻击者可在 30 天内持续续期，违反可撤销要求。因此否决；logout 必须撤销服务端 refresh family，同时保持业务幂等。

### 采用方案

采用「HS256 短效 JWT access token + 不透明 SHA-256 哈希持久化的 refresh token + family 轮换与复用检测 + BCrypt cost 12」的组合，详见上文「决策」。

## 理由（Rationale）

- 在单一信任边界内以最低密钥管理成本满足认证与撤销需求，避免过度设计（对齐 ADR-0001 的模块化单体与独立 Gateway 边界）。
- 把「可撤销性」放在服务端唯一可信的 MySQL 事务中，避免把安全关键状态寄托于无状态 JWT 或可能不可用的 Redis。
- 契约与令牌策略同步冻结在 `contracts/openapi/platform.yaml`、`docs/05-API-CONTRACTS.md` 与本 ADR，为 T02–T10 提供单一验收基线，防止各岗位自行发明字段或错误码。

## 验证方式（Verification）

- `corepack pnpm check:openapi` 通过；5 个认证与个人空间接口、固定错误码枚举、Bearer 安全方案与响应头均在契约中可查。
- T04 单元测试覆盖 Bearer filter 的 4 种分支（缺失、格式错误、签名无效、过期/合法），且必须校验 `iss`=`ielts-platform`、`aud`=`ielts-web`、`exp`、`sub` 与 `tid`；并断言来自 A 租户的 token 不能读到 B 租户上下文（越权用例挂到 T09）。
- T07 集成测试覆盖：注册 → 登录 → `me` → refresh → 旧 refresh 复用被拒（`TOKEN_REVOKED` 且整族撤销）→ 重复 logout 返回 204；并发同邮箱注册仅成功一次。
- T09 契约测试校验 register/login/me 与错误响应的 JSON Schema，并断言 `error.code`，不只断言状态码。
- 密钥不得出现在仓库、日志或测试输出中；Redis 停机时按本 ADR 的降级策略仍能完成认证闭环。
