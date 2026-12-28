# modules/ — 业务模块设计

> 状态：有效（索引）
> 规则：只在模块有「独立业务规则」时单独成篇；纯 CRUD 模块不立文档，规范见 `docs/standards/DOCUMENTATION_STANDARDS.md` §5。

| 模块 | 设计文档 | 状态 | 说明 |
|---|---|---|---|
| 词汇 vocabulary | [vocabulary.md](vocabulary.md) | 有效 | 词书门禁、每书计划、任务分层、FSRS、统计隔离 |
| 身份 identity | 无（见 `docs/06-SECURITY.md` + `docs/adr/0003`） | — | 令牌策略已由 ADR 覆盖 |
| 练习 practice | 无（见 `docs/05-API-CONTRACTS.md` + `docs/paper-package-format.md`） | — | 规则集中在判分器，接口在契约 |
| 写作 writing | [writing.md](writing.md) | 有效 | 提交排队、版本链、引擎选择与降级、`model_id` 口径（T85/T88） |
| 管理后台 admin | 无（见 `docs/05`） | — | 复杂业务在 vocabulary/practice 各自模块内 |
| 仪表盘 dashboard | 无（见 `PROJECT_STATUS` §3 与 `TASK_REGISTRY` T80） | — | 只读聚合 |

新增模块文档时必须包含：边界、数据、业务规则（指到方法）、接口、测试证据、已知限制（`DOCUMENTATION_STANDARDS.md` §3）。
