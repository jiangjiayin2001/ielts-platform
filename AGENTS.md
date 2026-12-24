# AGENTS.md — 多智能体协作与开发规则

本文件面向所有在本仓库工作的 AI agent（主控、子 agent、外部评审），同时是本项目的**协作约束**与**开发约束**唯一入口。
与 `docs/` 中正式文档冲突时，以 `docs/` 与已 Accepted 的 `docs/adr/` 为准；发现冲突必须停下来报 `NEEDS-DECISION`。

---

## 0. 每个 agent 的必读顺序

1. 本文件 `AGENTS.md`
2. `docs/README.md`（文档导航：每篇的状态与写权限，避免把"规划"当"现状"）
3. `docs/backlog/board.md`（当前迭代状态）+ `docs/11-ROADMAP.md`（阶段目标）
4. 自己的任务卡（`docs/backlog/` 下）
5. 任务涉及领域文档：`docs/01-PROJECT-CHARTER.md`、`docs/03-ARCHITECTURE.md`、`docs/04-DATABASE-DESIGN.md`、`docs/05-API-CONTRACTS.md`、`docs/06-SECURITY.md`、`docs/07-DEV-ENVIRONMENT.md`（测试门禁已并入）
6. `contracts/openapi/platform.yaml`（接口契约）
7. 决策背景：`docs/adr/`（已 Accepted 的决策不得擅自推翻）

禁止只读任务卡就开始写代码。

---

## 1. 角色与写权限

| 代号 | 角色 | 可写范围 | 不可写 |
|---|---|---|---|
| L1 | Tech Lead / 集成者（主控） | 全仓库；负责合并、共享文件 | — |
| W1 | 后端工程师（Java） | `services/java/business-api/src/**` | 模块 `pom.xml`、`application*.yml`、迁移文件名 |
| W2 | 前端工程师（Vue） | `apps/web/src/**`、`apps/web/tests` | `package.json`、`vite.config.ts`、锁文件 |
| W3 | AI 工程师（Python） | `services/ai-service/src/**`、`services/ai-service/tests/**` | `pyproject.toml`、`uv.lock` |
| Q1 | 测试 / 安全审查 | `**/src/test/**`、`services/ai-service/tests/**`、`scripts/e2e/**` | 生产代码 |
| D1 | 文档 / DevOps | `docs/**`、`README.md`、`scripts/**`（非 e2e） | 业务代码 |
| A1 | 架构 / 契约 | `contracts/**`、`docs/adr/**`、`docs/0*.md` | 业务代码 |

规则：

- **同一时刻，一个目录树只能有一个写入者。** 两个 agent 不得同时改同一文件。
- 需要改“不可写”文件时，**不直接改**，在交付报告里写“共享文件变更请求”，由 L1 统一改。
- 审查者不得审查自己写的代码。

---

## 2. 车道（并行边界）

| 车道 | 目录 | 并行度 |
|---|---|---|
| A 后端 | `services/java/business-api` | 串行，一次一个任务 |
| B 前端 | `apps/web` | 串行，一次一个任务 |
| C 支撑 | `contracts/`、`docs/`、`scripts/`、`services/ai-service` | 可与 A/B 并行 |

M1 阶段后端保持单车道：`pom.xml`、`application.yml`、Flyway 版本号都是共享资源。
等 M2 领域模块拆分完成后，才允许按 Java package 并行。

---

## 3. 分支与 worktree

- 生产主干：`main`（受保护，只接受来自 `release/*` 或 `hotfix/*` 的 PR）。
- 开发集成分支：`develop`（默认分支，所有 `feature/*` 合入这里）。
- 任务分支：`feature/<任务ID>`，例如 `feature/m1-1-t04`；线上问题用 `hotfix/<任务ID>`。
- 发布分支：`release/vX.Y.Z`，从 `develop` 切出，验收通过后合入 `main` 并打标签。
- 完整模型见 `docs/07-DEV-ENVIRONMENT.md`（分支与环境已并入）。
- 新克隆仓库后执行 `.\scripts\dev\setup-git.ps1` 启用 `pre-push` 钩子：直接推送 `main` / `develop` 会被拒绝。
- 每个写代码的任务使用独立 worktree：

```powershell
.\scripts\dev\worktree.ps1 -Action new -Task m1-1-t04
```

- 一个任务 = 一个分支 = 一个 worktree = 一个 agent。
- 合并前必须先 rebase 到目标分支最新（`develop` 或 `main`）。
- 禁止 `git push --force`、`git reset --hard` 到他人分支。

---

## 4. 共享文件锁（只有 L1 可改）

- `package.json`、`pnpm-lock.yaml`、`pnpm-workspace.yaml`
- `services/java/pom.xml`、`services/java/*/pom.xml`
- `services/ai-service/pyproject.toml`、`uv.lock`
- `services/java/business-api/src/main/resources/application*.yml`
- `compose.yaml`、`infra/**`
- `.github/workflows/**`
- `contracts/openapi/platform.yaml`（仅 A1 可改）
- `secrets/**`（任何人不得读取内容或提交）

新增依赖必须由 L1 统一添加，并说明版本、用途、许可证。

---

## 5. Flyway 迁移版本分段

| 区段 | 归属 |
|---|---|
| V1–V9 | M0 基础设施（已占用） |
| V10–V19 | 身份、令牌、审计、管理员学员管理（M1-1，当前到 V11，已冻结） |
| V20–V29 | 题库与学习目标（M1-2） |
| V30–V39 | 听力 / 阅读 / 练习与作答记录 |
| V40–V49 | 写作、AI 任务与报告 |

范围内**没有**租户、机构、班级、计费相关迁移；新增这类表属于范围变更，必须先改 `docs/01-PROJECT-CHARTER.md` 与 ADR。

规则：

- 同一任务内的迁移文件版本号连续且唯一，不得复用已合并的版本号。
- 迁移一旦合并，**只增不改**；修正用新版本。
- 每个迁移必须可在空库上从头执行成功。
- 破坏性变更（删表/删列）必须先有 ADR 和备份方案。

---

## 6. Definition of Done 与必跑命令

任务完成必须同时满足：

- [ ] 符合任务卡验收标准
- [ ] 有对应单元/接口测试，且**实际执行通过**
- [ ] 不含密钥、真实用户数据、生产数据
- [ ] API 变更同步 `contracts/openapi/platform.yaml`
- [ ] 数据库变更提供迁移文件并验证
- [ ] 日志含 traceId，错误不泄露堆栈
- [ ] 代码格式与 lint 通过
- [ ] 报告了已知限制

必跑命令（按改动范围选择，全部在仓库根目录执行）：

```powershell
# 前端改动
corepack pnpm check:web

# Java 改动
.\services\java\mvnw.cmd -B -f services\java\pom.xml verify

# Python 改动
uv --directory services/ai-service run ruff check .
uv --directory services/ai-service run ruff format --check .
uv --directory services/ai-service run mypy src
uv --directory services/ai-service run pytest

# 契约改动
corepack pnpm check:openapi

# 合并前（L1 执行）
corepack pnpm ci:check
```

未实际运行的命令，不得写“通过”。

---

## 7. 交付报告格式（每个任务固定输出）

```text
任务ID：
状态：DONE / BLOCKED / NEEDS-DECISION
实现摘要：（3–5 行）
修改文件：（完整路径列表）
新增依赖：无 / 名称+版本+用途
数据库迁移：无 / 文件名+说明
执行过的命令与真实结果：（命令 → exit code / 通过数）
验收标准逐条对照：（✅/❌ + 证据）
已知限制与风险：
共享文件变更请求：无 / 具体内容
下一步建议：
```

---

## 8. 必须停下来的情况

遇到以下情况，停止编码，标记 `NEEDS-DECISION` 并说明选项与影响：

- 业务规则文档没有写清楚，且不同理解会导致不同数据结构或接口。
- 需要新增外部依赖、外部服务或付费资源。
- 需要修改共享文件锁清单中的文件。
- 需要破坏性数据库变更。
- 发现文档之间互相矛盾。
- 验收标准无法用自动化测试验证。

**禁止用“先随便实现一个”绕过不确定性。**

---

## 9. 安全红线

- 不读取、不输出、不提交 `secrets/` 内容。
- 不执行 `docker compose down -v`。
- 不删除用户未提交的改动、不清理未知文件。
- 不把 `.env`、Token、密码、完整作文、音频原文写入日志或 Prompt。
- 不引入未经审核的第三方脚本或二进制。
- 不在生产/共享环境执行写操作。

---

## 10. 当前阶段

- 当前里程碑：**M1-1 身份与管理员学员管理收尾**（认证、令牌、管理员 API 与后台页面已完成；剩 T09 越权矩阵、T10 E2E 冒烟）。
- 任务看板：`docs/backlog/board.md`（唯一状态源）
- 任务卡：`docs/backlog/M1-1-auth.md`
- 协作流程说明：`collab/05-协作流程手册.md`
- 基线（2026-12-24）：Java `business-api` 141 例、Web 12 文件 53 例、`ci:check` 退出码 0。

---

## 11. 开发约束（写代码前必读）

- **范围**：只有 `STUDENT` 与 `ADMIN` 两种角色，无租户、无教师/机构、无班级/套餐。任何"多租户/机构"设计一律视为过期方案。
- **分层**：Controller 只做参数校验与响应组装；业务规则放 service；SQL 只在 repository；前端不写业务判定。
- **接口**：对外输入必须校验；统一信封与错误码见 `docs/05-API-CONTRACTS.md`；OpenAPI 与实现必须同 PR 同步。
- **数据**：分页必须有上限；排序字段、可筛选字段走白名单；时间统一 UTC 存储、API 用 ISO 8601；金额禁用浮点。
- **安全**：不信任客户端传入的身份、角色、配额；日志包含 traceId，但不写密码、Token、完整作文、音频原文；错误响应不返回堆栈。
- **依赖**：不引入无必要依赖，版本必须锁定；新增依赖由 L1 统一添加并说明用途与许可证。
- **不猜业务**：规则不清就 `NEEDS-DECISION`，禁止"先随便实现一个"。
