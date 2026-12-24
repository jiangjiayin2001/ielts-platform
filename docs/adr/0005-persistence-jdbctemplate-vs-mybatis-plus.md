# ADR 0005 · 持久层：JdbcTemplate 还是 MyBatis-Plus

- 状态：~~Accepted~~ → **Superseded by [ADR 0006](0006-persistence-mybatis.md)**（2026-12-24，产品负责人决定改用原生 MyBatis）
- 决策人：L1（技术总监）
- 影响范围：`services/java/**` 全部数据访问

> 本文保留作评审留痕：其中"不引入 MyBatis-Plus"的结论仍然有效（ADR 0006 继续不引入）；被取代的是"继续只用 JdbcTemplate"这一条。

## 一、结论

**现在不引入 MyBatis-Plus（也不引入 MyBatis / JPA），继续用 Spring `JdbcTemplate` + 手写 SQL + 显式 DTO 映射。**

## 二、为什么

1. **版本不兼容（硬阻塞）**：项目是 Spring Boot **4.2**（Spring Framework 7）。MyBatis-Plus 目前只有 `mybatis-plus-boot-starter`（Boot 2）和 `mybatis-plus-spring-boot3-starter`（Boot 3，Spring Framework 6）两个 starter，最新版本 3.5.x，**没有 Boot 4 的 starter/autoconfigure**。Boot 4 把 autoconfigure 拆成了独立模块，Boot 3 starter 的条件装配在 Boot 4 上不能保证生效，装上去大概率启动即失败或静默不装配。
2. **我们用不到它的主要卖点**：MP 省的是"简单 CRUD 样板"。我们现在的写操作几乎全是**带业务条件的 UPDATE**（状态变更的条件更新、refresh 的原子轮换、未来的额度扣减与幂等 upsert），这些必须手写 SQL 才能表达；MP 的 `BaseMapper` 帮不上，反而逼我们绕开它写自定义 SQL。
3. **隐式行为与审计要求冲突**：MP 的逻辑删除、自动填充、`updateById` 全字段覆盖，会悄默改掉不该改的列（例如把状态/审计字段一起覆盖），与"每个写路径都要可解释、可审计"的规范冲突。`updateById` 的全字段覆盖恰好是 ADR 0004 里要避免的"覆盖别人修改"。
4. **冲突检测仍然要手写**：MP 的 `@Version` 只在"读实体→改实体→updateById"链路生效，我们选的是条件 UPDATE（见 ADR 0004），用不上。
5. **它是社区项目**：核心 ORM 能力由 MyBatis 承担，MP 提供增强层，版本节奏跟随 Spring 生态但明显滞后。Boot 4 这种大版本断代时，等 starter 比换框架更省心。

## 三、什么情况下重新评估（写清楚条件，不凭感觉改）

- MyBatis-Plus 官方发布 Boot 4 starter，且本项目出现**大量结构相同的简单列表/详情 CRUD**（不是条件更新），手写 SQL 明显成为瓶颈；
- 或者团队规模扩大、需要新人零成本上手常规 CRUD，且愿意接受隐式行为带来的评审成本；
- 重新评估时的候选顺序：**手写 SQL 分页工具 < MyBatis（不 Plus，显式 XML/注解）< jOOQ（类型安全 SQL）< MyBatis-Plus**。MP 排最后，因为它的"魔法"最多、可解释性最差。

## 四、当下要守住的规范

- SQL 只在 `repository` 层；Service 不拼 SQL 字符串，排序列必须走白名单（已实现 `StudentSortKey`）。
- 所有 LIST 查询必须有上限（分页 size 上限 / 导出行数上限），走 `@ConfigurationProperties`，不硬编码。
- 所有"按条件改一行"的写操作返回影响行数，按 0 行语义分别映射错误码（不存在 / 状态冲突 / 额度不足），不统一抛一个异常。
- 迁移脚本只增不改，DDL 与代码同 PR。
