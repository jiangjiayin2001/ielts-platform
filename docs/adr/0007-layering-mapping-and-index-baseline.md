# ADR 0007 — 分层结构、映射规范与并发/索引基线

- 状态：Accepted
- 日期：2026-12-24
- 关联：ADR 0004（并发与幂等）、ADR 0006（原生 MyBatis）、决策台账 D19 / D21
- 决策人：L1（技术总监）；外部评审：ChatGPT（架构与数据库设计）

## 1. 背景

T14-1 已把 `identity` 从 `JdbcTemplate` 切到原生 MyBatis。剩下 `admin` 模块仍走 Jdbc，存在"两套访问方式并存"的过渡期。同时评审中反复出现四类问题：包结构要不要改六边形、条件更新与审计如何同事务、分页与导出怎么做、索引与时间列怎么定。本 ADR 一次性把结论钉住，后续切片只照做，不再逐次讨论。

## 2. 决策

### D7.1 分层结构：维持"controller / service / repository + mapper"，不引入六边形

- 业务模块只有 `identity`、`admin` 两个，拆 `api/application/domain/infrastructure` 只会增加跳转层级，不产生隔离收益。
- 硬约束（新代码一律遵守）：
  - 一个业务模块一个包：`business/<module>/{api,dto,service,repository,domain,mapper,security}`；
  - SQL 只允许出现在 `resources/mappers/<module>/*.xml`，Java 里不许拼 SQL 字符串；
  - `mapper` 接口按业务模块组织，禁止把所有 Mapper 堆进一个全局 `mapper` 包；
  - XML `namespace` 必须等于 Mapper 接口全限定名；XML 目录层级与接口包层级一致；
  - Controller 不直接依赖 Mapper；Mapper 不依赖 Service。

### D7.2 条件更新 + 审计：同一事务，按"影响行数"决定写不写审计

- `updateStatus` 保持 ADR 0004 语义：`expectedStatus` 进 `WHERE`，返回 `affected rows`，禁止先查再改。
- `service` 层同一事务内分支（顺序即优先级）：

| 场景 | rows | 响应 | 审计 |
|---|---|---|---|
| 学员不存在 | 0 且查无此人 | 404 `STUDENT_NOT_FOUND` | 不写 |
| 状态已被别人改成同目标 | 0 且当前 == 目标 | 200 幂等（返回当前状态） | **不写**变更事件 |
| 状态已被别人改成别的值 | 0 且当前 != 目标 | 409 `STUDENT_STATUS_CONFLICT` | 写一条 `FAILURE`（`note` 记冲突） |
| 本次真正完成转换 | 1 | 200 | 写一条 `SUCCESS` |

- 审计写入必须与 `UPDATE` 同事务（同一 `@Transactional` 方法内），审计失败即整体回滚；审计表插入不得吞异常。
- 幂等分支"0 行 + 目标已达成"的判定允许一次只读查询（按主键查 `status`），这是唯一允许的"先读"，且只用于错误分类，不参与写。

### D7.3 分页与导出

- 列表：保留 offset 分页，默认 20、上限 100（`app.admin.page.*`），与已冻结契约一致；数据量过万后再评估 keyset。
- 导出：上限 5000 行，**沿用现有实现**——同一个 repository 查询（`LIMIT maxRows + 1`，多取一行防并发插入导致静默截断）+ 内存拼 CSV 字节。**不引入** MyBatis `Cursor`，也**不新写** `JdbcTemplate` 流式 `ResultSet`：MyBatis `Cursor` 需要手动管理 `SqlSession` 生命周期，Web 请求里容易泄漏；而 5000 行以内的字节数组在内存里完全可控，换流式只增加回归面、不带来可感知收益。真到导出量级撑不住（>1 万行或响应超时）再单独立项做异步导出任务。
  - 说明（当前代码事实，勿按想象写文档）：`StudentExportWriter` 吃的是已查询到的行集，写出 `byte[]` + BOM + CRLF；**代码里没有任何 `fetchSize` 流式导出**。

### D7.3-b 过渡期双栈的真实边界（防止文档与代码脱节）

T14-1 把 `identity` 的**用户表**（`users` + `user_profiles`）迁到 MyBatis；T14-2 把 `admin` 模块整体迁完并删除 `JdbcAdminStudentRepository`。以下仍是 `JdbcTemplate`，属**已知过渡期**：

| 仍用 JdbcTemplate | 位置 | 何时处理 |
|---|---|---|
| `refresh_tokens` 读写与撤销 | `JdbcRefreshTokenRepository` | 后续切片（学籍/会话治理时一并迁） |
| `audit_logs` 写入 | `JdbcAuditLogRepository` | 同上 |
| 健康检查与 schema 就绪探测 | `DatabaseReadinessHealthIndicator`、`DatabaseSchemaReadinessRunner` | 永久保留（基础设施探针，不属业务仓储） |

已迁完：`admin` 学员查询/条件更新 → `AdminStudentMapper` + `mappers/admin/AdminStudentMapper.xml`（T14-2，PR #24）；两个模块共用的 UUID 映射已收口到 `com.ielts.platform.business.persistence.UuidTypeHandler`。

### D7.4 数据库

- `users.status` 保持 `VARCHAR(16)` + `CHECK`，不改 `ENUM`：`ENUM` 加值要 DDL，且跨库迁移差。
- 索引：
  - `users(status, created_at, id)` —— 支撑管理端"按状态筛选 + 按创建时间排序分页"；
  - `audit_logs(target_user_id, created_at)` —— 支撑"按学员查审计"；
  - `audit_logs(created_at)` —— 支撑"按时间查审计"与清理任务；
  - 既有 `idx_users_status_created`、`idx_users_last_login` 若与上面重复，T14-3 收口时删除重复项（以 `EXPLAIN` 为准，不靠猜）。
  - T14-3 实测结论：**无需改动**。`V11` 建的就是 `idx_users_status_created(status, created_at)` 与 `idx_users_last_login(last_login_at)`，与 `idx_users_role_created(role, created_at)`、`audit_logs` 三条索引互不重复；InnoDB 二级索引隐式附带主键 `id`，所以 `(status, created_at)` 实际等价于本节要求的 `(status, created_at, id)`。V11 已部署，按 D13 追加原则不回改历史迁移。
- 时间列统一 `DATETIME(3)`（毫秒精度，`Instant` 直读），不使用 `TIMESTAMP`（2038 与时区隐式转换）。

### D7.5 迁移顺序与过渡期

- 以**业务模块**为单位整体切换：`admin` 模块一次性把读 + 写迁完，不在同一模块内留"半 MyBatis 半 Jdbc"。
- 模块间允许短期并存（`identity` 的用户表已 MyBatis、`admin` 仍 Jdbc、`refresh_tokens` / `audit_logs` 仍 Jdbc），但事务边界只在 `service` 层，且**禁止跨模块共享事务性方法**；一个用例只碰一个模块的写。
- 迁移时先补集成测试再删旧实现：新 Mapper 的 SQL 断言 + 条件更新 0/1 行用例必须先绿，旧 `Jdbc*Repository` 才允许删除。

### D7.6 并发与隔离级别

- 隔离级别保持 MySQL 默认 `REPEATABLE READ`，不做全局修改。
- 死锁（`1213`）在**事务外**重试 2–3 次并做随机退避；`1205` 先查原因再决定是否重试。
- 不加 `users.version`、不加 `ETag`：状态接口用 `expectedStatus` 已足够表达冲突（与 ADR 0004 一致）。

## 3. 影响

- T14-2 只需按 D7.1 / D7.2 / D7.5 落 `admin` 模块；导出不动，降低回归面。
- T14-3 已按 D7.4 完成索引复核（无需增删）并补齐 `docs/04` 的索引说明；`UuidTypeHandler` 归位到 `persistence` 包。
- 后续 M1-2 的练习结果入库直接沿用 D7.2 的"影响行数 + 唯一键"双保险，不再新造一致性约定。

## 4. 未采纳方案

- 六边形分层：模块只有两个，收益不抵成本。
- MyBatis `Cursor` 导出：`SqlSession` 生命周期风险高于收益。
- `users.version` 乐观锁列：两值状态机下 `expectedStatus` 已覆盖，多列编辑场景留到"资料编辑"功能时再评估。
