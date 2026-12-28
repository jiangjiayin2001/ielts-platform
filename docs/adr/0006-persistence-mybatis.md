# ADR 0006 — 持久层改用原生 MyBatis（不引入 MyBatis-Plus）

- 状态：**Accepted**（2026-12-24，产品负责人决策）
- 取代：`ADR 0005` 中"继续只用 JdbcTemplate"的结论（0005 保留，作为当时的评审留痕）
- 相关：决策台账 D20、D19（并发控制）；`docs/04-DATABASE-DESIGN.md`

## 1. 背景

M1-1 之前，全部数据访问是手写 `JdbcTemplate` + 字符串 SQL，共 12 个 repository。问题：

1. SQL 与 Java 混在同一个类里，长 SQL 可读性差，评审时容易漏看条件。
2. 同一张表的列名重复出现在多处，改表结构靠全局搜索。
3. 结果集映射全靠手写 `RowMapper`，列多时容易错位。
4. 条件 UPDATE（如 `WHERE id=? AND status=?`）与审计写入混在方法体里，边界不清。

产品负责人要求：**换成原生 MyBatis（明确不要 MyBatis-Plus）**，代码要规范、可管理。

## 2. 决策

1. 持久层框架：**MyBatis 原生**（`org.mybatis:mybatis`），通过 `mybatis-spring` 的 `SqlSessionTemplate` 参与 Spring 事务。
2. **不引入 MyBatis-Plus**（理由见 §3）。
3. 保留 Spring `JdbcTemplate`，但**仅限两类场景**：① 报表/CSV 导出的流式读取；② 一次性批处理脚本。新增业务读写一律走 Mapper。
4. 迁移采用**逐模块切片**，不做一次性重写；每个切片必须保持 141 个既有测试全绿。

## 3. 为什么不是 MyBatis-Plus

| 维度 | 结论 |
|---|---|
| Boot 4 支持 | MyBatis-Plus 最新 `mybatis-plus-spring-boot3-starter` 只面向 Boot 3，**没有 Boot 4 starter**；本项目是 Spring Boot 4.2 / Spring Framework 7 |
| 写操作形态 | 本项目写操作几乎全是**带业务条件的 UPDATE**（改状态、撤销令牌、扣额度），`BaseMapper` 的 `updateById` 用不上 |
| 覆盖风险 | `updateById` 是全字段覆盖，会把 `status`、审计列、`updated_at` 悄悄改回旧值 |
| 乐观锁 | MP 的 `@Version` 只在"读实体 → 改实体"链路生效；我们的并发控制是"旧状态进 WHERE"，与 MP 模型不一致（见 ADR 0004） |
| 反范式 | MP 的 ActiveRecord、代码生成器会把表结构泄漏到 service 层，和当前分层（api/domain/service/repository）冲突 |

## 4. 版本与依赖（已核验，非推测）

| 构件 | 版本 | 依据 |
|---|---|---|
| `org.mybatis:mybatis` | 3.5.19 | `mybatis-spring:4.1.0` 的 pom 声明 |
| `org.mybatis:mybatis-spring` | **4.1.0** | 已在 Maven 中央仓库拉取成功；pom 内 `spring.version=7.0.8`、`spring-boot.version=4.1.0`、`java.version=17` |
| `org.mybatis.spring.boot:mybatis-spring-boot-starter` | **4.1.0** | 已拉取成功（基于 Boot 4.1.0 构建），本项目 Boot 4.2.0 |

**接入策略（按顺序尝试，前一步失败才走下一步）：**

1. 先试官方 starter `4.1.0`（自动装配，代码最少）。
2. 若 starter 在 Boot 4.2.0 下自动装配失败（`AutoConfiguration.imports` 或 `DataSource` 装配问题），**不降级 Boot、不改 Boot 版本**，改为只引 `mybatis` + `mybatis-spring:4.1.0`，手写 `SqlSessionFactoryBean` + `SqlSessionTemplate` + `@MapperScan` 的 `MyBatisConfiguration`。
3. 两条路都失败才回到 `NEEDS-DECISION`，不允许自己写一个"自制 ORM"。

## 5. 目录与命名规范（硬约束）

```text
services/java/business-api/src/main/java/com/ielts/platform/business/
├── config/MyBatisConfiguration.java          # @MapperScan("...business.**.mapper")
├── identity/
│   ├── mapper/UserMapper.java                # 接口，方法即 SQL 语义
│   └── domain/User.java                      # 实体（只放字段，不放 SQL）
└── admin/
    └── mapper/AdminStudentMapper.java

services/java/business-api/src/main/resources/
├── application.yml                           # mybatis.* 配置集中在这里
└── mappers/
    ├── identity/UserMapper.xml
    └── admin/AdminStudentMapper.xml
```

- **XML 必须与接口同名同结构**：`mappers/<module>/<Interface>.xml`，`namespace` = 接口全限定名，少一个字符都算错。
- 公共列抽 `<sql id="Base_Column_List">`；结果映射统一用 `<resultMap id="XxxResultMap" type="...">`，**禁止依赖 `SELECT *` + 自动映射**处理多表查询。
- 配置项固定：`mybatis.mapper-locations=classpath:mappers/**/*.xml`、`mybatis.configuration.map-underscore-to-camel-case=true`、`mybatis.type-aliases-package=com.ielts.platform.business`.
- 方法参数超过 1 个必须 `@Param` 显式命名；**禁止 `${}` 拼接**（排序字段、列名也必须走服务端白名单后作为常量传入 SQL，不允许前端字符串直接拼）。
- 接口方法命名：`selectXxxById` / `selectXxxPage` / `insertXxx` / `updateXxxStatus` / `countXxx`；返回集合不加后缀。
- SQL 里不写业务分支（不在 `<if>` 里做权限判断）；权限与状态机判断留在 service。

## 6. 事务、并发与批量

- 事务边界在 service：`@Transactional`；Mapper 不自己开事务，也不手动 `SqlSession`。
- 同一 `@Transactional` 内的多次 Mapper 调用共享同一连接（`SqlSessionTemplate` + `DataSourceTransactionManager`），依赖这一点实现"改状态 + 撤销 refresh 家族 + 写审计"的同事务一致性。
- **条件 UPDATE 保持既有语义**：`int updated = mapper.updateStatus(id, expectedStatus, targetStatus, note)`；`updated == 0` 时按 ADR 0004 的三分支（404 / 幂等 200 / 409）处理，**任何情况下不得改成"先查再改"**。
- 批量插入：≤ 500 行用 `<foreach>`；更大批量用 `ExecutorType.BATCH` 或分批提交，分批大小写进注释。
- 列表查询必须带 `LIMIT`（沿用 `app.admin.page-size.max`）；导出用流式读取，不把 5000 行一次性装进内存。

## 7. 测试策略

- **不引入 `@MybatisTest`**：它来自 starter-test，Boot 4 下未验证，不为测试引入未验证依赖。
- Mapper 正确性用**真实 MySQL 集成测试**（compose 的 mysql 服务，或后续 Testcontainers）；至少覆盖：条件 UPDATE 的 0 行 / 1 行两种结果、分页边界、`LIMIT` 生效。
- 业务层与接口层继续用现有 MockMvc + 内存实现，保证 141 个既有测试不改语义。
- XML 必须能被 Spring 上下文加载（应用启动测试即覆盖），避免"XML 路径写错只在运行时炸"。

## 8. 迁移节奏

| 切片 | 范围 | 出口条件 |
|---|---|---|
| T14-1 基座与试点 | 依赖 + `MyBatisConfiguration` + `mappers/` 目录 + `identity` 模块的 users 查询/更新 | 应用可启动、既有 141 例全绿、新增 mapper 集成测试通过 |
| T14-2 管理员模块 | `admin` 模块（列表/详情/状态/审计/导出查询） | 141 例 + 新增用例全绿，409 语义不变 |
| T14-3 收口 | 删除迁移后无用的手写 RowMapper/SQL 常量、更新 `docs/04`、`docs/07`、看板 | `ci:check` 0，文档与代码一致 |

每个切片一个 PR，禁止一个 PR 把 12 个 repository 全换掉。

## 9. 风险与回退

| 风险 | 处置 |
|---|---|
| starter 4.1.0 与 Boot 4.2.0 不兼容 | 走 §4 第 2 步的手写装配；仍失败则 `NEEDS-DECISION` |
| XML 与接口不一致（namespace/方法名）只在运行时暴露 | 启动测试 + 每个 mapper 至少一个冒烟查询 |
| 动态 SQL 被写成字符串拼接 | PR 评审强制检查 `${}`：出现即驳回 |
| 双栈（JdbcTemplate + MyBatis）被质疑不规范 | 已在 §2.3 限定用途，新代码默认 Mapper |
| 迁移期间并发语义回退 | 条件 UPDATE 用集成测试锁死"0 行 / 1 行"两支 |

**回退路径**：MyBatis 迁移在切片内完成前不影响主干；若某切片失败，直接关闭该 PR，`JdbcTemplate` 版本仍在 `develop` 可用。
