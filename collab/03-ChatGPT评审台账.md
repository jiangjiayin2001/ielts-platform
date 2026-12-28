# 03-ChatGPT 评审台账

> 用途：ChatGPT 免费网页版是唯一的外部第二意见来源（无 API）。这里记录**问过什么、它怎么说、我们采没采**，避免重复提问、也避免"问完就忘"。
> 红线：不外发账号密码/密钥/生产数据；只发必要 diff 与脱敏日志；额度耗尽**不自动购买**。

## 怎么问（模板）

```
背景（3 行内）：IELTS SaaS，Spring Boot 4 + Vue 3 单体多模块，M1 做认证闭环。
已定：{一句话说明已接受的决策，避免它重复建议}
问题（只问一个决策点）：{具体问题}
约束：{不许改的技术选型 / 已有契约}
请给：结论 + 3 条以内理由 + 什么情况下该选另一个方案。
```

**关键**：一次只问一个决策点。问"架构怎么设计"只会得到一篇正确的废话；问"A 还是 B，为什么"才会得到可用结论。

---

## 台账

### C1 · 2026-12-24 · 令牌签名算法
- 问：access JWT 用 HS256 还是 RS256？
- 答：**HS256**。理由：单体多模块、网关与业务同部署域、无第三方验证方；免密钥分发；性能更好。
- 采纳：是 → `docs/adr/0003-auth-token-strategy.md`
- 附带结论：若将来网关与业务拆成独立信任边界、或出现不持私钥的验证方 → 改 RS256。

### C2 · 2026-12-24 · T01 契约与实现二次评审
- 问：审 5 个认证接口的 OpenAPI + ADR 0003，找必须修复的问题。
- 答：4 必须修复 / 4 建议 / 4 存疑。
- 采纳：全部必须修复项已落地（R2.1 fix1.md 编号 1–6）。
- **其中 A3 是真漏洞**：logout 未校验 refreshToken 归属 → 可拿别人的 token 登出。已修为"不属于当前身份 → 401，不透露存在性"。

### C3 · 2026-12-24 · T04 安全链与 logout 的冲突（L5）→ 已解决
- 问：`/api/v1/auth/**` 若整体 permitAll，logout 变匿名可调；三候选 A（精确放行 login/register/refresh，logout 与 /me 认证）、B（全放行 + 手工解析）、C（拆 public/secure 路径）选哪个。
- 答：**选 A**。
  - 理由：最小权限；logout 与 /me 由 Spring Security 统一认证，避免手工解析身份；新增认证接口不会因通配放行而意外暴露。
  - 最容易写错的一处：`POST /api/v1/auth/logout` **必须要求认证，不能进匿名白名单**；且 `requestMatchers` 要**同时匹配 HTTP 方法与路径**，不能按路径前缀放行整个 `/api/v1/auth/**`。
  - access token 过期时的 logout：返回 **401 + `UNAUTHORIZED`**。refresh token 不能替代 access token 认证；若将来要"过期也能注销"，另行设计明确机制，不能暗中放宽契约。
  - 网关配合：确保 `/api/v1/auth/**` 完整转发到业务 API；不得在网关统一拦截 `/auth/**`；不得因匿名接口而放行整段认证路径；最终授权以 Spring Security 为准。
- 采纳：是 → 技术债 **L5 关闭**，T04 按 A 方案实施（见 `collab/01-决策台账.md` D11）。

---

## 提问纪律

- 每次问完，把"问了什么/答了什么/采没采"写回这里，哪怕结论是"它答得不对，没采"。
- 它的回答必须被**验证**才能进代码：让它给可检验的判断（状态码、边界条件、失败行为），不要只收"建议加强校验"这种无法验收的话。
- 它说的与 `docs/adr/` 已接受决策冲突时，以 ADR 为准，并把冲突记下来。

### C4 · 2026-12-24 · 砍掉教师/机构后的角色、迁移与管理员安全
- 问：只保留学员 + 管理员两类角色，角色模型 / V10 迁移 / 管理员安全怎么定。
- 答：
  1. 角色模型 **选 A**：`users.role` 单列。B（多对多）会给当前零需求加关联表与查询复杂度，C（完整 RBAC）业务上没有必要。
  2. 迁移 **选 C**：改写 V10 + 删本地库重建。前提是「未发布生产、无用户数据、无他人已执行」。
  3. 管理员安全：**最小 RBAC + 数据访问控制**——后端强制授权、审计、字段脱敏、分页与导出限额。
- 它特别点出的两个坑（已写进 D14）：
  - **注册接口必须强制 STUDENT**，`role` 不能由请求体传入，否则任何人都能把自己注册成管理员。
  - `hasRole("ADMIN")` 对应的 authority 实际是 `ROLE_ADMIN`，前缀写错会变成人人无权。
- 采纳：三条全采，一处偏离——它建议单独的 `admin_audit_logs`，本项目合并进通用 `audit_logs`。
- 推翻条件：V10 已进共享环境 → 迁移改走 V11；出现多角色/动态角色 → 角色模型改 B。
### C5 · 2026-12-24 · 要不要上乐观锁（含性能与幂等边界）
- 问：单实例 Spring Boot 4 + JdbcTemplate + MySQL 8.4，管理端改状态/未来学习记录、额度、资料编辑，要不要 ersion 乐观锁？性能与契约怎么权衡？
- 答（要点）：
  1. **分级**：额度扣减「必须」原子扣减；学习记录「唯一索引 + 幂等写入」；users.status「可选」——条件 UPDATE 已足够；efresh_tokens 不需要额外 version（原子轮换 + 	oken_hash 唯一）；审计日志只追加。
  2. **状态接口用 expectedStatus 放 WHERE**，0 行 → 409 冲突；重复请求落到同状态时幂等成功，**不重复产生状态变更审计**。
  3. **性能**：乐观锁不是无锁，仍取行锁；条件 UPDATE 最省；SELECT FOR UPDATE 持锁最长，只在多行多步时用；隔离级别保持默认 REPEATABLE READ，不盲目改 RC；死锁错误 1213 在事务外有限重试 2–3 次。
  4. **幂等 ≠ 乐观锁**：网络重试靠幂等键/唯一索引，覆盖冲突靠 version 或条件 WHERE，余额靠 emaining >= ?。
  5. **当前阶段不要 ETag/If-Match，也不要全局 ersion**；等出现"完整资料整体编辑"再上 ersion（字段级 PATCH 仍不需要）。
- 采纳：结论全采 → docs/adr/0004-concurrency-and-idempotency.md + 决策 D19；**唯一偏离**：它建议新增 dmin_audit_logs 表，本项目沿用通用 udit_logs（与 D14 一致）。
- 落地：本轮 T13（expectedStatus + 409 + 幂等审计）派给后端；额度/学习记录的幂等键等 M1-2 建表时按 ADR 执行。

### C6 · 2026-12-24 · 能不能用 MyBatis-Plus
- 问：这个项目可以用 MyBatis-Plus 吗？
- 自查（不靠印象，查 Maven 仓库）：com.baomidou 目前只有 mybatis-plus-boot-starter（Boot 2）与 mybatis-plus-spring-boot3-starter（Boot 3，最新 3.5.x），**没有 Boot 4 starter**；本项目是 Spring Boot 4.2 / Spring Framework 7 → 条件装配不保证生效。
- 结论：**不用**，继续 JdbcTemplate + 手写 SQL。理由见 docs/adr/0005-persistence-jdbctemplate-vs-mybatis-plus.md：①Boot 4 无官方 starter；②我们的写操作几乎全是带业务条件的 UPDATE，BaseMapper 帮不上；③updateById 全字段覆盖会悄悄改掉状态/审计列，与"每条写路径可解释可审计"冲突；④MP 的 @Version 只在读实体→改实体链路生效，我们选条件 UPDATE，用不上。
- 重评估条件：MP 出 Boot 4 starter 且出现大量同构简单 CRUD 时，候选顺序为 手写分页工具 < MyBatis < jOOQ < MyBatis-Plus。