# 13 — 分支模型、环境与发布规范

> 目标：单人 + 多 agent 也能按企业标准交付：谁能改哪个分支、代码怎么从开发走到生产、每个环境用什么数据，都有明确规则。
> 相关：`AGENTS.md`（agent 写权限）、`docs/12-MULTI-AGENT-WORKFLOW.md`（协作流程）、`docs/10-TESTING-QUALITY.md`（质量门禁）。

---

## 1. 三个环境（运行时目标，不是分支）

| 环境 | 名称 | 用途 | 数据 | 部署来源 | 访问方式 |
|---|---|---|---|---|---|
| 本地开发 | `development` | 日常编码、单元测试 | 本地 Docker Volume，可随时重建 | 开发者本机 `docker compose up` | `http://localhost:5173` |
| 测试 / 预发 | `test`（staging） | 集成验证、验收、演示 | 独立 MySQL/Redis，**禁止使用生产数据** | `release/*` 分支或手动触发 | 内网域名 / 临时公网（待配置） |
| 生产 | `production` | 真实用户 | 生产 RDS/Redis，最小权限账号 | `main` 上的 `vX.Y.Z` 标签，人工审批（审批规则需 GitHub Pro） | 正式域名 + TLS |

关键认知：

- **环境不是分支。** 分支是代码线，环境是部署目标。`develop` 不等于“测试环境”，`main` 也不等于“生产已上线”。
- 同一份镜像应当在 test 验证后**原样**晋升到 production，不在生产重新构建。
- 环境差异只体现在配置与密钥，不体现在代码分支上。

当前阶段只有本地环境是真实可用的；test / production 先在 GitHub Environments 中占位，等云资源（ACK / ACR / RDS）确定后接部署流水线。

---

## 2. 分支模型（Git Flow-lite）

```text
main        ●────────────●──────────────●──────→  生产，只接受 release / hotfix
             \          /              /
release/*     ●──●──●──●              /          验收分支，只修 bug
               \                     /
develop     ●───●───●───●───●───●───●────────→  默认分支，集成分支
             \     /     \     /
feature/*     ●───●       ●───●                  单个任务，短生命周期
```

| 分支 | 来源 | 合入目标 | 生命周期 | 规则 |
|---|---|---|---|---|
| `main` | — | — | 永久 | 生产代码；禁止直接 push；只接受 `release/*`、`hotfix/*` 的 PR；必须 CI 全绿；线性历史；禁止 force push / 删除 |
| `develop` | `main` | — | 永久 | **默认分支**；所有 `feature/*` 合入；必须 CI 全绿；禁止直接 push |
| `feature/<task-id>` | `develop` | `develop` | ≤ 3 天 | 一个任务一条；命名与看板任务 ID 一致，如 `feature/m1-1-t04` |
| `release/vX.Y.Z` | `develop` | `main` + `develop` | 1–5 天 | 只修 bug、改版本号、补文档；**不合并新功能** |
| `hotfix/<task-id>` | `main` | `main` + `develop` | ≤ 1 天 | 只修线上问题；合入后打 patch 标签 |

补充规则：

- 分支存活超过 3 天必须拆分或重开，避免长期分叉。
- 所有合并走 PR，PR 标题格式：`<type>(<scope>): <summary>`，type 取 `feat|fix|docs|refactor|test|chore|ci`。
- 合并策略：squash merge（保持 `develop` 历史干净），`main` 只接受来自 release/hotfix 的合并提交。
- 禁止 `git push --force` 到 `main` / `develop`。

---

## 3. 版本与标签

- 语义化版本：`vMAJOR.MINOR.PATCH`，例如 `v0.1.0`、`v0.2.0`、`v0.2.1`。
- 标签**只在 `main` 上打**，且必须指向通过 CI 的提交。
- `MAJOR`：不兼容的 API/数据变更；`MINOR`：向后兼容的功能；`PATCH`：向后兼容的修复。
- 每个标签附 Release Notes（自动生成 + 人工补充“数据库迁移 / 配置变更 / 已知问题”）。
- 版本号同步位置：`package.json`、`services/java/pom.xml`、`services/ai-service/pyproject.toml`。

---

## 4. 代码如何从开发走到生产

```text
1. 从 develop 切 feature/<task-id>（worktree 隔离）
2. 开发 + 自检 + PR 到 develop
3. CI 四门禁全绿 + 审查通过 → squash 合入 develop
4. 准备发布：从 develop 切 release/vX.Y.Z，只修 bug、改版本号
5. 部署 release 分支到 test 环境，跑 smoke / 验收
6. 验收通过：PR release → main，审批后合并
7. 在 main 打 vX.Y.Z 标签 → 触发 Release 工作流
8. 部署该标签到 production，跑生产 smoke
9. 把 release 分支回合并到 develop（避免修复丢失）
```

线上紧急问题：

```text
main → hotfix/<task-id> → 修复 + 测试 → PR 到 main → 打 vX.Y.(Z+1)
→ 部署 production → 回合并到 develop
```

---

## 5. 环境配置与密钥

| 配置项 | development | test | production |
|---|---|---|---|
| `APP_ENV` | `development` | `test` | `production` |
| 数据库 | 本地 MySQL 容器 | 独立实例，脱敏数据 | 生产 RDS，最小权限账号 |
| Redis | 本地容器 | 独立实例 | 生产实例 |
| 密钥来源 | `secrets/`（不入库） | GitHub Environment secrets | KMS / Secrets Manager |
| 日志级别 | `INFO` / `DEBUG` 可调 | `INFO` | `INFO`，禁止 `DEBUG` |
| 错误详情 | 可含 traceId | 可含 traceId | 仅 traceId，绝不返回堆栈 |

规则：

- `.env.example` 是唯一模板，新增配置必须同步更新。
- 每个环境独立密钥，禁止跨环境复用。
- 生产数据不得导入测试环境；需要样本时用脱敏或合成数据。
- 数据库迁移遵循 expand-and-contract：先加字段/表 → 发布兼容代码 → 再清理旧结构。

---

## 6. CI / CD 工作流

| 工作流 | 触发 | 做什么 |
|---|---|---|
| `.github/workflows/ci.yml` | PR 到 `main`/`develop`；push 到 `main`/`develop`/`release/**`/`hotfix/**`；可被复用 | Web / Java / Python / OpenAPI 四段检查；同分支新提交自动取消旧运行 |
| `.github/workflows/release.yml` | push 标签 `v*.*.*` | 先复用 CI，再创建 GitHub Release（自动生成说明） |

门禁即合并条件（与 `docs/10-TESTING-QUALITY.md` 一致）：

- Web：类型检查、ESLint、Prettier、Vitest、生产构建。
- Java：Maven Wrapper 多模块 `verify`。
- Python：Ruff、format、mypy、pytest。
- OpenAPI：Redocly lint。

部署流水线在云资源确定后新增（构建镜像 → 推送 ACR → Helm 升级 ACK）。当前不创建“假部署”工作流，避免绿色假象。

---

## 7. 分支保护（当前受限，已用本地钩子兜底）

**现状**：仓库是 GitHub Free 的私有仓库，服务端分支保护不可用，API 会返回：

```text
Upgrade to GitHub Pro or make this repository public to enable this feature.
```

所以现在用三层兜底：

1. **本地 `pre-push` 钩子**：直接推送 `main` / `develop` 会被拒绝，必须走 PR。
   安装：`.\scripts\dev\setup-git.ps1`（新克隆仓库后执行一次）。
2. **CI 门禁**：`main` / `develop` / `release/**` / `hotfix/**` 的 push 与 PR 都会跑四段检查。
3. **流程约束**：PR 模板、`AGENTS.md` 写权限、L1 统一合并。

升级 GitHub Pro（或把仓库改为 public）后，设置 `GITHUB_TOKEN` 执行：

```powershell
$env:GITHUB_TOKEN = "<有 repo 权限的 token>"
.\scripts\github\apply-branch-protection.ps1
```

目标配置：

| 设置 | `main` | `develop` |
|---|---|---|
| 禁止直接 push | ✅ | ✅ |
| 必须走 PR | ✅ | ✅ |
| 必需状态检查 | Web / Java / Python / OpenAPI | 同左 |
| 分支必须最新 | ✅ | ✅ |
| 线性历史 | ✅ | ✅ |
| 禁止 force push | ✅ | ✅ |
| 禁止删除 | ✅ | ✅ |
| 必须解决评论 | ✅ | ✅ |
| 必需审批数 | 0（单人阶段） | 0（单人阶段） |

说明：单人开发无法给自己审批，所以审批数设为 0，用“必需状态检查 + 线性历史”兜底。团队扩到 2 人以上时改为 1 个审批 + `CODEOWNERS`。

---

## 8. 多 agent 与分支的配合

- 子 agent 只能推 `feature/*` / `hotfix/*`，**永远不能 push `main` / `develop`**。
- PR 可以由 L1（主控）创建，合并也只有 L1 执行。
- 每个 agent 一个 worktree，目录名 = 任务 ID，分支名 = `feature/<任务ID>`：

```powershell
.\scripts\dev\worktree.ps1 -Action new -Task m1-1-t04          # 基于 develop
.\scripts\dev\worktree.ps1 -Action new -Task fix-login -Kind hotfix  # 基于 main
```

- 合并前在 worktree 内 rebase 目标分支，再由 L1 跑 `.\scripts\dev\gate.ps1`。

---

## 9. 发布前检查清单

- [ ] `develop` 上 CI 全绿，无未解决评论
- [ ] 版本号已在三处同步
- [ ] 数据库迁移在空库与现有库都验证过
- [ ] test 环境完成 smoke：注册/登录/核心页面/健康检查
- [ ] 变更说明包含：新功能、配置变更、迁移、已知问题
- [ ] 回滚方案：上一镜像标签 + 迁移回滚策略
- [ ] 生产审批人已确认
- [ ] 发布后 30 分钟内观察错误率、延迟、日志

---

## 10. 首次配置清单（GitHub 侧）

已完成（由主控通过 API 配置）：

- 远端 `origin`，`main` / `develop` 推送
- 默认分支 `develop`
- GitHub Environments：`test`、`production`（已创建；production 人工审批需 Pro）
- 标签 `v0.1.0`
- 本地 `pre-push` 钩子（`core.hooksPath=.githooks`）

受 GitHub Free 限制、暂未完成：

- 服务端分支保护 / Rulesets（需 GitHub Pro 或公开仓库）
- 环境审批规则（production 的 Required reviewers 同样需 Pro；环境本身已创建）
- 升级后执行 `.\scripts\github\apply-branch-protection.ps1` 补齐分支保护；环境审批在
  Settings → Environments → production 添加 Required reviewers。

待人工确认（涉及账号安全或付费资源）：

- Actions 允许 GitHub 托管的 runner（默认已允许）
- 开启 Secret Scanning / Dependabot alerts（仓库 Settings → Code security）
- test / production 的实际部署目标与域名
- 团队扩展后：把必需审批数改为 1，并启用 `CODEOWNERS`
