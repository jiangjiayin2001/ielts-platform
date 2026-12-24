# 任务看板

> 唯一状态源。只有 L1（主控）可以修改本文件，子 agent 只读。
> 状态：`TODO` / `IN_PROGRESS` / `REVIEW` / `BLOCKED` / `DONE`
> 任务卡：`docs/backlog/M1-1-auth.md`（仅保留粗粒度清单，细则以契约与派单包为准）

## 当前迭代：M1-1 身份、认证与管理员后台

角色模型：仅两类角色 `STUDENT`（学员）/ `ADMIN`（管理员）。**没有教师端、机构端、租户**。

| ID | 任务 | 车道 | 依赖 | 状态 | 分支 | 备注 |
|---|---|---|---|---|---|---|
| T00 | 环境与基线对齐 | L1 | — | DONE | develop | `ci:check` exit 0；Node 22.23.2 偏差已知（L4） |
| T01 | 契约冻结：认证与个人空间 | A1 | T00 | DONE | develop | PR #14 → `e274132`；5 接口 + 8 错误码 + ADR 0003 |
| T02 | 迁移：身份与角色（去租户） | W1 | T01 | DONE | develop | PR #15 建 10 表 → R6 改写为 4 表（users / user_profiles / refresh_tokens / audit_logs），applied v10 实测通过 |
| T03 | 统一响应与全局异常 | W1 | T02 | DONE | develop | PR #16 → `ce84452`；信封/异常/4xx 不落 500 |
| T04 | 安全基座与 JWT（去租户、双角色） | W1 | T03 | DONE | develop | R5 + R5.1 修订；`SecurityConfig` 精确放行、`ROLE_ADMIN` 保护 `/api/v1/admin/**`、无 role claim 不授权；Java 92 例、全仓 107 例（自测），L1 复核 `mvnw verify` exit 0 |
| T05 | 前端基建（路由/状态/请求层） | W2 | T01, T04 | IN_PROGRESS | — | Vite+Vue3+TS 骨架已存在；补 router/pinia/axios 与 `/api/v1` 客户端、错误码中文映射 |
| T06 | 登录页与注册页 | W2 | T05 | IN_PROGRESS | — | 按契约 4.1/4.2；错误码映射；不展示后端 message |
| T07 | 认证接口实现 | W1 | T04 | IN_PROGRESS | — | register/login/refresh/logout/me；轮换 + family 复用检测；logout 校验 token 归属 |
| T08 | 学员仪表盘 | W2 | T06, T07 | TODO | — | 先空状态，不造假数据 |
| T09 | 契约与越权测试 | Q1 | T06, T07 | TODO | — | 覆盖矩阵：401/403/409/429/轮换/复用 |
| T10 | E2E 冒烟与文档 | D1 | T07, T08 | TODO | — | smoke-auth.ps1 |
| T11 | 管理员后台 API（学员管理） | W1 | T07 | TODO | — | `GET /api/v1/admin/students`、`/{id}`、`/{id}/learning-records`、`POST /students/export`；最小 RBAC + 审计 + 脱敏 + 分页限额（D14） |
| T12 | 管理员后台前端（学员管理页） | W2 | T11, T05 | TODO | — | 列表/详情/禁用启用/导出；仅 ADMIN 可见入口；无教师/机构模块 |

## 下一迭代（排期待定）

- M1-2 学员资料与账号治理：资料编辑、禁用/启用、审计查询页。
- M2-1 词汇：词表、收藏、生词本、间隔复习。
- M2-2 阅读/听力：题库、答题、判分、错题。

## 技术债与前置条件

| ID | 内容 | 优先级 | 归属 |
|---|---|---|---|
| L1 | 缺「非法 APP_ENV 启动即失败」的集成测试 | P2 | M1 配置治理 |
| L2 | 两份环境校验器未抽公共模块 | P3 | 后续重构 |
| L3 | 校验规则需单一事实源 | P2 | M1 配置治理 |
| L4 | 本机 Node 22.23.2 未升 24.19.0（门禁已绿，engine 仅告警） | P3 | 待用户确认 |
| L5 | ~~T04 放行清单与 logout 冲突~~ **已关闭** | — | 定案精确放行（D11） |
| L6 | 限流维度（IP / 账号 / 组合）未定 | P2 | T07 设计时定 |
| L7 | `compose.yaml` 固定镜像 tag `m0-8`，改迁移不重建镜像则新迁移不生效（docs/07 §5.1） | P1 | 每次改迁移必做 |
| L8 | 重建镜像的构建上下文是 `services/java`，易错（docs/07 §5.1） | P2 | 已固化 |
| L9 | 12 个 Dependabot 分支未评估 | P3 | 维护窗口 |
| L10 | Actions 免费并发 5，PR 的 CI 结论常未回读 | P2 | 合并前必查 |

## 变更记录

| 日期 | 变更 | 操作人 |
|---|---|---|
| 2026-12-24 | 初始化看板与 M1-1 任务卡 | L1 |
| 2026-12-24 | T00 收口：`ci:check` 基线 62.1s（exit 0）；遗留 L4 | L1 |
| 2026-12-24 | T01 完成：PR #14 → `e274132`；HS256 定案、ADR 0003；新增 L5/L6 | L1 |
| 2026-12-24 | 文档整理：新增 `docs/README.md` 导航，ADR 模板迁入（`ae26a65`） | L1 |
| 2026-12-24 | T02 完成：PR #15 → `3d17b24`；暴露 L7/L8 | L1 |
| 2026-12-24 | T03 完成：PR #16 → `ce84452`；新增 `collab/` 协作落盘区 | L1 |
| 2026-12-24 | **范围变更（D12–D14）**：取消教师端/机构端/租户，角色收敛为 STUDENT/ADMIN；V10 改写为 4 表并重建库；新增 T11/T12；删除 M1-3 多租户迭代 | L1 |
| 2026-12-24 | T04 完成：R5 交付 + R5.1 去租户修订；`mvnw verify` exit 0，L1 复核通过 | L1 |
