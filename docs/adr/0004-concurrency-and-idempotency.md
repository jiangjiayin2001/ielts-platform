# ADR 0004 · 并发控制与幂等（乐观锁要不要用）

- 状态：Accepted（2026-12-24）
- 决策人：L1（技术总监），评审来源：ChatGPT 讨论 C5 + InnoDB 语义核对
- 影响范围：`users`（状态/资料）、`refresh_tokens`、未来 `learning_records` / 额度表

## 一、问题

是否给业务表加 `version` 列做乐观锁？哪些写路径必须做并发控制？性能和契约怎么权衡？

## 二、结论（先给答案）

| 场景 | 结论 | 机制 |
|---|---|---|
| 管理员改学员状态（当前唯一多人写同一行的路径） | **不做 version** | 条件 UPDATE：`WHERE id=? AND status=<expectedStatus>`，0 行 → 409 `STUDENT_STATUS_CONFLICT` |
| 状态已经是目标状态（重复点击/重试） | **幂等成功，不产生第二次审计事件** | 先按目标状态比对，直接返回当前快照 |
| 认证 refresh 轮换 | **不做 version** | `UPDATE ... WHERE token_hash=? AND revoked_at IS NULL AND expires_at>now()`，影响行数≠1 即拒绝；复用即整族撤销（已实现） |
| 学员资料（未来多字段整体编辑表单） | **建议 version** | `WHERE id=? AND version=?`，冲突返回 409 |
| 学员资料（字段级 PATCH，各改各的字段） | **不需要 version** | 只 `SET` 被改字段，天然不互相覆盖 |
| 学习记录提交（未来） | **必须幂等，不需要 version** | `UNIQUE(student_id, attempt_id)` + `INSERT ... ON DUPLICATE KEY UPDATE`（MySQL 8.4 用行别名，不用已弃用的 `VALUES()`）；只允许提交一次则冲突返回已有结果 |
| 套餐/AI 批改额度（未来） | **必须原子扣减** | `UPDATE ... SET remaining = remaining - ? WHERE student_id=? AND remaining >= ?` + 流水表 `UNIQUE(student_id, business_type, business_id)` |
| 审计日志 | **不需要** | 只追加，不改历史 |

一句话：**乐观锁解决"覆盖别人改的数据"，幂等解决"同一请求执行两次"，余额类解决"不能扣成负数"。三件事不能用一个 version 打天下。** 我们现在真正需要的第一件（多人改同一状态）用条件更新就够，加 version 是成本大于收益。

## 三、契约变化（D19 一并冻结）

`PATCH /api/v1/admin/students/{studentId}/status` 请求体增加**可选**字段 `expectedStatus`：

```json
{ "status": "SUSPENDED", "reason": "违反平台规定", "expectedStatus": "ACTIVE" }
```

- 传了 `expectedStatus`：服务端把旧状态放进 WHERE，0 行更新 → `409 STUDENT_STATUS_CONFLICT`（前端提示"状态已变化，请刷新"）。
- 不传：保持现状（按当前读到的状态直接改），只做幂等判定。
- 当前状态已等于目标状态：200 返回当前快照，**不写第二条状态变更审计**。
- `expectedStatus == status`：400 字段级校验失败（无意义请求）。
- 仍不做 `If-Match`/ETag：单一状态资源、两值状态机，ETag 的收益抵不过契约复杂度；等出现"完整资料编辑"时按 ADR 要求用 `version`，也不用 ETag 混搭。

## 四、性能判断（为什么不上悲观锁/不上 version）

- 条件 UPDATE 与 version UPDATE 都是 InnoDB 行锁，**乐观锁不是无锁**；差别只在冲突检测靠 WHERE 还是靠版本号。我们的状态接口 WHERE 条件就是业务语义，等于免费拿到版本检查。
- `SELECT FOR UPDATE` 锁持有时间 = 从查询到事务结束，管理端接口里还要写审计、可能导数据，持锁会变长；只有多行多步（套餐转移、退款冻结）才值得。
- 隔离级别：**保持 MySQL 默认 REPEATABLE READ**，不全局调 RC。普通 SELECT 走一致性读不阻塞写；调整隔离级别要单独评估 gap lock 与重复读语义。
- 死锁规则：同事务内固定加锁顺序（按主键升序）、事务内不调外部服务（AI、HTTP）、WHERE 必须有索引、能用原子 UPDATE 就不先 SELECT 再 UPDATE、批量分批、1213 死锁在事务外有限重试 2–3 次（`@Transactional` 本身不重试）。

## 五、落地清单（本轮 → 未来）

1. 本轮（T13）：`expectedStatus` + 条件 UPDATE + 409 + 幂等去重审计；前端带上 `expectedStatus` 并对 409 做"刷新后重试"。
2. 额度/学习记录表落地时：唯一业务键先进迁移，再写代码；不允许"先查再插"。
3. 什么时候明确**不做**：单写者路径（审计日志、状态流水追加）、纯查询、只有一个人能改的配置表。

## 六、被否决的替代方案

- **全表加 `version` 列**：所有写路径都要 SELECT 版本 + 重试逻辑，管理端状态接口根本不读完整实体，收益为零。
- **改用 `SELECT FOR UPDATE` 锁行再改**：锁粒度更大、持锁更久，管理端接口还得写审计，容易把锁拖长。
- **上乐观锁框架（JPA `@Version`）**：我们不用 JPA（见 ADR 0005），且与"显式 SQL + 审计"的风格冲突。
