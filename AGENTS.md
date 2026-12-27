# AGENTS.md — 项目开发与维护规则（唯一入口）

> 面向在此仓库工作的 AI agent 与人类开发者。**开工前必须读完本文件。**
> 与 `docs/` 冲突时，按 `docs/project-governance/SOURCE_OF_TRUTH.md` 判定谁为准；判不了就停下来报 `NEEDS-DECISION`。

---

## 0. 必读顺序

1. 本文件
2. `docs/project-governance/SOURCE_OF_TRUTH.md`（哪类信息以什么为准）
3. `docs/project-management/PROJECT_STATUS.md`（当前真实状态）+ `TASK_REGISTRY.md`（任务与状态）
4. `docs/standards/FILE_NAMING.md` + `DOCUMENTATION_STANDARDS.md`（写文件/写文档的规范）
5. 任务涉及领域：`docs/architecture/MODULE-MAP.md`、`docs/modules/*.md`、`docs/04-DATABASE-DESIGN.md`、`docs/05-API-CONTRACTS.md`、`docs/06-SECURITY.md`、`docs/07-DEV-ENVIRONMENT.md`
6. `contracts/openapi/platform.yaml`（接口契约）
7. `docs/adr/`（已 Accepted 的决策不得擅自推翻）

**禁止只读任务卡就开始写代码。**

---

## 1. 工作模式（单 Agent）

- 本项目当前由**一个 AI Agent** 负责开发与维护，同时承担项目管理员、架构审查、文档管理、文件治理、开发、测试。
- 不建立多 agent 权限矩阵，也不需要为并发写做目录锁；但**同一个文件在同一个任务里只能由一次改动完成**，不得两个任务并行改同一文件。
- 需要并行时按「后端 / 前端 / 支撑（contracts+docs+scripts）」三条线分工，共享文件（`pom.xml`、`package.json`、`compose.yaml`、`infra/**`、契约、迁移文件名）只由主线统一改。

---

## 2. 动手前的三件事

1. **先查再写**：用 `Grep`/`Glob` 找到现有实现，优先复用；不存在才新建。
2. **先定事实**：读迁移、契约、测试，确认要改的东西现在到底怎么工作。
3. **先划范围**：写在任务里（`TASK_REGISTRY.md` 一行：目标 / 修改范围 / 验收条件）。

---

## 3. 十条硬规则

1. 不凭空创建功能：先看代码与文档里是否已有等价实现。
2. 不随意改目录结构：新增顶层目录必须更新 `docs/architecture/MODULE-MAP.md` 与本文件。
3. 不创建重复文档：同主题只更新权威文档（见 `DOCUMENTATION_STANDARDS.md` §4）。
4. 不擅自改数据库结构：新增表/列必须走 Flyway 新版本 + `docs/04` 同步。
5. 不擅自改 API 契约：`contracts/openapi/platform.yaml` 与实现同 PR；删接口要走弃用流程。
6. 不编造完成状态：没有实跑证据不得写「通过」「已完成」。
7. 不删除用途不明的文件：先取证（引用、构建、部署、测试、脚本），取不到证就报告并保留。
8. 不覆盖他人/既有工作：不 `git reset --hard`、不 force push、不改历史提交。
9. 代码改完同步文档：行为变了，对应的 `docs/**` 必须同一次改动里更新。
10. 不把密钥写进仓库/日志/回复：`secrets/**` 不读内容、不提交、不打印。

---

## 4. 共享文件（只由主线改）

- 根 `package.json`、`pnpm-lock.yaml`、`pnpm-workspace.yaml`
- `services/java/pom.xml`、`services/java/*/pom.xml`
- `services/ai-service/pyproject.toml`、`uv.lock`
- `application*.yml`（两个 Java 服务）
- `compose.yaml`、`infra/**`、`.github/workflows/**`
- `contracts/openapi/platform.yaml`
- `docs/project-*/**`、`AGENTS.md`

新增依赖必须说明版本、用途、许可证，并确认已在 `.tool-versions` / 锁文件里锁定。

---

## 5. Flyway 迁移纪律（按实际占用，2026-12-26 核对）

| 区段 | 实际归属 |
|---|---|
| V1–V9 | M0 骨架 |
| V10–V11 | 身份与角色、管理员学员管理 |
| V12–V15 | 练习、四技能、试卷 |
| V16–V41 | 词汇为主（V20 题库元数据、V21 写作、V23 题库库、V24 运维、V25 账户安全、V26 资产；V37 自建词书唯一键、V38 删 `vocab_progress`、V39 词书选择软删除、V40 词库插图 URL 回填、V41 再补 36 个具体名词插图） |
| V18 / V19 | **历史空号**，不得补占位文件 |
| V42+ | 新任务从 V42 起连续编号（V40/V41 已被 T95 插图回填占用） |

规则：

- 一个任务内版本号连续且唯一；合并过的版本号永不复用。
- 迁移一旦部署，**只增不改**；修正用新版本。
- 每个迁移必须能在空库上从 V1 顺序执行成功。
- 破坏性变更（删表/删列）先写 ADR + 备份方案，并确认 `backups/` 有近期逻辑备份。

---

## 6. Definition of Done 与必跑命令

任务完成必须同时满足：

- [ ] 符合 `TASK_REGISTRY.md` 里该行的验收条件
- [ ] 有单测/接口测试并**实际执行通过**
- [ ] 契约同步（改接口时）
- [ ] 迁移同步（改表时）+ 空库可跑通
- [ ] 文档同步（行为/状态变化时）
- [ ] 命名符合 `FILE_NAMING.md`
- [ ] `scripts/governance/check-project.ps1` 无新增 ERROR
- [ ] 报告了已知限制与未完成项

必跑命令（仓库根目录，Windows PowerShell 5.1）：

```powershell
# 前端（含 vue-tsc + ESLint + Prettier + Vitest + build）
$env:Path='D:\bysj\node\;'+$env:Path; $env:CI='true'
corepack pnpm --filter @ielts/web check

# Java（编译 + 测试）
$env:JAVA_HOME='D:\JAVAJDK21'
.\services\java\mvnw.cmd -o -B test

# 契约（必须在 workspace 根）
corepack pnpm -w run check:openapi

# Python（需要 uv；本机已装于 ~/.local/bin。脚本统一用 `python -m`，
# 直接用 `uv run mypy` 在 Windows 上会报 trampoline 错误）
corepack pnpm check:python

# 治理自查（只报不删）
pwsh -NoProfile -File scripts/governance/check-project.ps1
```

未实际运行的命令，不得写「通过」。

### 6.1 打包前必须 clean

删除或改名 `src/main/resources` 下的任何资源（`mappers/**/*.xml`、`*.sql`、`*.yaml`）后，必须用 `mvnw -o -B -q clean package` 打包，不能用裸 `package`：增量打包不会清理 `target/classes`，已删的 XML 会被打进 jar，运行期 MyBatis 解析时报 `ClassNotFoundException`（2026-12-26 T84 真实事故）。`check-project.ps1` 第 13 项会把这类残留判 ERROR。

### 6.2 治理自检的口径（读报告前先看这条）

- 脚本只**报告**，不删除、不改写任何文件；`ERROR` 才让脚本 exit 1。
- 第 4 项重复文件检测对**已知成对副本**判 `INFO`：`infra/helm/ielts-platform/files/{mysql-init.sh,redis-start-secure.sh}` 与其 `infra/` 源文件必需同内容（Helm chart 要自带副本才能独立部署），一致性由第 5 项守护；其余任何同内容文件仍判 `WARN`，新增副本不要靠「改一行注释」绕过。
- 「工作区有 N 项未提交改动」在开发中是正常态，交付前应提交或说明。

---

## 7. 每次开发后的自查（十问）

1. 有没有产生重复文件或重复文档？
2. 有没有创建不必要的文档？
3. 有没有破坏目录规范或命名规范？
4. 有没有留下未使用代码/未用导出/未被引用的组件？（`check-project.ps1` 第 9/11/12/13 项会报；报出来也要人工确认动态引用再删）
5. 有没有改 API 契约？契约改了没？
6. 有没有新增迁移？空库能跑吗？
7. 文档是否需要更新？更新了吗？
8. 构建通过了吗？（删过 `resources` 下的文件就必须 `clean package`，见 §6.1）
9. 相关测试跑了吗？数字是多少？
10. 有没有未解决问题需要写进 `TASK_REGISTRY.md`？

---

## 8. 交付报告格式（固定）

```text
任务ID：
状态：DONE / BLOCKED / NEEDS-DECISION
实现摘要：（3–5 行）
修改文件：（完整路径列表）
新增依赖：无 / 名称+版本+用途
数据库迁移：无 / 文件名+说明
执行过的命令与真实结果：（命令 → exit code / 用例数）
验收条件逐条对照：（✅/❌ + 证据）
已知限制与风险：
下一步建议：
```

---

## 9. 必须停下来的情况

- 业务规则不清，不同理解会导致不同表结构或接口。
- 需要新增外部依赖、外部服务或付费资源。
- 需要破坏性数据库变更。
- 发现文档之间互相矛盾，且无法用代码/ADR 判定。
- 验收标准无法用自动化方式验证。
- 遇到用途不明、可能是唯一副本的文件。

**禁止用「先随便实现一个」绕过不确定性。**

---

## 10. 安全红线

- 不读、不输出、不提交 `secrets/`。
- 不执行 `docker compose down -v`；不删 `data/`、`backups/`。
- 不删除用户未提交的改动、不清理用途不明的文件。
- 不把 `.env`、Token、密码、完整作文、音频原文写进日志或回复。
- 不在生产/共享环境做写操作。

---

## 11. 当前阶段（2026-12-26）

- 版本基线：数据库 **V41**、镜像 `ielts-web:m0-79` / `ielts-business-api:m0-58` / `ielts-ai-service:m0-11`、Java 21 / Spring Boot 4.2.0、Vue 3.5 / Vite 8.4、Node 24.19 / pnpm 11.25。
- 门禁基线：Java **538 例**（business-api 519 + api-gateway 19）、Web **46 文件 336 例**、`check:openapi` exit 0、`check:python` exit 0（pytest 25）、`vocabulary-books.ps1` **70 项**、`vocabulary-notebook.ps1` **9 项**、`writing-review.ps1` **19 项**、`smoke.ps1` **30 项**。（T79 删 15 个旧 SRS 用例、T72 加 1 个，538 是当前基线。）
- 里程碑：M1 完成、M2 基本完成；M3 AI 批改只有规则引擎（见 `ROADMAP.md`）。
- 任务与待办：`docs/project-management/TASK_REGISTRY.md`（唯一状态源）。历史流水在 `docs/backlog/board.md`。

---

## 12. 开发约束（写代码前必读）

- **范围**：只有 `STUDENT` 与 `ADMIN` 两种角色，无租户、无教师/机构、无班级/套餐。任何"多租户/机构"设计一律视为过期方案。
- **分层**：Controller 只做参数校验与响应组装；业务规则在 service；SQL 只在 mapper/repository；前端不写业务判定。
- **单一实现**：同一业务规则只允许一处实现（例：词汇计划校验只在 `VocabularyPlanRules`，掌握阈值只在 `VocabularyMastery`）。
- **接口**：统一信封与错误码见 `docs/05-API-CONTRACTS.md`；OpenAPI 与实现必须同步。
- **数据**：分页必须有上限；排序/筛选字段走白名单；时间统一 UTC 存储、API 用 ISO 8601；金额禁用浮点。
- **安全**：不信任客户端传入的身份/角色/配额；日志含 traceId，但不写密码、Token、完整作文、音频原文；错误响应不返回堆栈。
- **依赖**：不引入无必要依赖，版本锁定；新增依赖说明用途与许可证。
- **不猜业务**：规则不清就 `NEEDS-DECISION`。
