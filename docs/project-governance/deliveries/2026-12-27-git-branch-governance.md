# Git 分支体系收口：远端 31 支 → 2 支，长跑支线并入 `develop`

> 状态：已完成
> 依据：`git ls-remote`、`git rev-list --left-right --count`、`git merge-base --is-ancestor`、`git cherry`、`git diff <tree>`、GitHub API（`pulls` / `commits/<sha>/check-runs` / `actions/runs`）、CI 运行记录

## 1. 结论先行

| 项 | 改前 | 改后 |
| --- | --- | --- |
| 远端分支 | **31** 支 | **2** 支（`main`、`develop`） |
| 本地分支 | 11 支 | **2** 支（`main`、`develop`；本文的临时分支合并后即删） |
| `develop` | `32fb099`（只有 #29 一个压缩提交，落后开发线 **99** 提交） | `feab1b3`（2026-12-27 收口时），已含开发线全部 100 个提交 |
| 长跑支线 | `feat/m1-2-practice-backend`：99 个提交未进主干 | 已并入 `develop`，分支删除（tip `2e7f0cb`） |
| 默认分支 | `develop` | `develop`（不变，`origin/HEAD -> origin/develop`） |
| 强推 | 未使用 | 未使用（全程快进 `git push` / `git push --delete`） |

累计删除远端分支 **29** 个（上一轮 17 个已合并分支 + 本轮 12 个），本地分支从 11 支收到 2 支。

## 2. 判据：为什么不是「看名字删」

删除前逐支过三道机器判据，任一不过就不动：

1. `git merge-base --is-ancestor <branch-tip> origin/develop` 为真（内容已在主干）；
2. 或 `git cherry origin/develop <branch>` 全部为 `-`（补丁等价提交已在主干）；
3. 或 GitHub API `commits/<sha>/pulls` 能查到关联 PR 且 `merged=true`。

对「疑似废弃但无法证明已合并」的分支一律保留并列入风险清单，不猜、不删。

## 3. 第二阶段：99 提交分叉怎么合的

`feat/m1-2-practice-backend` 领先 `origin/develop` **99** 提交、落后 1 提交；`git merge-tree` 预演 **68 个文件冲突**。硬合会毁掉开发线内容，所以先做归因：

- 双方不是「两条独立工作线」：#29（`32fb099`）是同一批工作的**压缩提交**，`git cherry` 对 99 个提交全判 `+` 只是压缩提交造成的假象；
- `origin/main` 完全被开发线包含（`git merge-base --is-ancestor origin/main feat/...` 判定 `True`），所以 develop 相对开发线**只有 #29 一个提交**；
- #29 触及 124 个文件，与开发线同路径相比 **90 个文件有差异**，逐条比对全部是开发线更新的内容（T84 删 `AdminPractice*`、T92~T97 等）。

据此采用「只并历史、不动内容」的做法：

1. 在开发线上 `git merge origin/develop -X ours`，把 develop 变成它的祖先；
2. 合并后 Git 仍把 **20 个 T84 已删除的 `admin/practice/**` 旧文件**带了回来（#29 是在删除之前打的包），另有 README / `router/index.ts` / `StudentHomeView.vue` 3 处旧写法覆盖——逐个列清后用 `git rm` + `git checkout f2217f8 -- .` 把树恢复成开发线本身，再 `git commit --amend` 固定；
3. 结果：合并提交 `2e7f0cb` 的双亲是 `f2217f8`（开发线）与 `32fb099`（develop），而 `git diff f2217f8 2e7f0cb` **输出为空**——历史关系拿到了，内容一个字节没改；
4. 走 PR #31 合并进 `develop`（`8fa9024`），既没有强推，也没有丢 develop 的 #29。

合并后 `git diff origin/develop origin/feat/m1-2-practice-backend` 同样为空，可反证两边内容一致。

## 4. 依赖治理（dependabot 11 个 PR）

11 个开放 PR 按「能不能被 CI 证明」分流，而不是按「依赖看起来新不新」：

| 处理 | PR | 依据 |
| --- | --- | --- |
| 合并 | #5 checkout 7.0.1、#6 setup-python 7.1.0、#7 setup-uv 10.4.2 | 四个作业全绿 |
| 合并 | #32 maven-minor（4 项，Spring Boot 4.2.0→4.2.1 等） | 四个作业全绿；#8 是同组旧版本，已被 #32 覆盖 |
| 合并 | #30 npm-minor（9 项） | 四个作业全绿 |
| 合并 | #34 setup-java 6.3.0、#35 setup-node 7.2.0、#36 fastapi 0.168.3→0.168.4 | 三个都跑满四作业全绿后才合 |
| 换成一条 | #1 fastapi、#2 ruff、#3 mypy、#4 uvicorn → **#33** | 见下 |
| 关闭 | #8（重复组）、#10 @types/node 26、#11 typescript 7.1.2 | 见下 |

**pip 四个 PR 为什么必然红**：它们只改 `pyproject.toml`、没有重锁 `uv.lock`，而 CI 的 `uv sync --locked` 要求锁文件与清单一致——这是结构性失败，不是网络抖动。#33 一次性升级四个包后本地 `uv lock` 重锁（30 个依赖里只有这 4 个变动，其余 26 个不动），本地 `sync --locked / ruff check / ruff format --check / mypy src / pytest 25` 全绿，CI 四作业全绿后合并。同时把 `.github/dependabot.yml` 的 `pip` 生态改成 `uv`，让 dependabot 以后自己连带锁文件一起改；改完立刻验证：新 PR #36 的锁文件更新是正常的。

**#11 TypeScript 7.1.2 关掉的真实原因**（不是「大版本不敢升」）：

```
Error [ERR_PACKAGE_PATH_NOT_EXPORTED]: Package subpath './lib/tsc' is not defined by "exports"
in .../vue-tsc@3.3.14_typescript@7.1.2/node_modules/typescript/package.json
```

`vue-tsc` 3.3.14 依赖 `typescript/lib/tsc` 内部子路径，TS 7 已把它移出 `exports`——上游不兼容，等 `vue-tsc` 支持后再试，当前锁 TypeScript 6.0.3。

**#10 @types/node 26 关掉的原因**：CI 运行时是 Node **24.19.0**，类型声明跳到 26 会让代码「合法」调用 Node 24 上不存在的 API，类型层面反而失真；应与运行时大版本对齐后再升。

## 5. 第三阶段：验证

- 树一致性：`git diff f2217f8 2e7f0cb` 空；删除前 `git diff origin/develop origin/feat/m1-2-practice-backend` 空。
- 本地门禁（合并后实跑，2026-12-27）：
  - `scripts/governance/check-project.ps1` → **ERROR 0 / WARN 0**（4 条 INFO）；
  - Java `mvnw -B -f services/java/pom.xml test` → **BUILD SUCCESS**，`Tests run: 19`（gateway）+ `Tests run: 520`（business-api）= **539 例 0 失败 0 error**；
  - Web `pnpm --filter @ielts/web check` → **46 文件 / 339 例通过** + `vue-tsc` + ESLint + Prettier + `vite build`，exit 0；
  - Python `pnpm check:python` → exit 0：ruff `All checks passed` / **21 文件**格式正确 / mypy 11 文件无问题 / pytest **25** 通过。
- CI：`develop` 每次合并后的 push 运行全绿；被合并 PR 的 Web / Java / Python / OpenAPI 四作业均 `success`。
- 远端结构：`git ls-remote --heads` 只剩 `develop`、`main`；本地 `main`、`develop` 与远端 `0/0`。
- 改动范围：除依赖声明（`services/ai-service/pyproject.toml` + `uv.lock`）、`.github/dependabot.yml`（生态名）、`services/java/mvnw.cmd`（按 `.gitattributes` 归一化行尾，消除永久「已修改」）外，无源码变更。

## 6. 风险清单

1. **分支保护没能落地**：用仓库 token 查 `GET /repos/{owner}/{repo}/branches/develop/protection` 返回 **403**（token scopes 只有 `gist, repo, workflow`）。需要在网页 Settings → Branches 手工勾：Require a pull request before merging、Do not allow force pushes、Do not allow deletions（`main` 同样）。
2. **`main` 落后 `develop` 140+ 个提交**（收口时 146）：这是 Git Flow 的正常状态（`main` 只吃 `release/*`），但也意味着「生产稳定分支」目前不代表线上状态；下次发版要建 `release/vX.Y.Z` 再合 `main`。
3. **同一批工作在历史里存在两份提交**：#29 的压缩提交与开发线的 100 个细提交都在 `develop` 历史里（没有重写历史）。这是「不覆盖主干有效提交」的代价，仓库体积略增，不影响内容。
4. **凭据**：`origin` URL 里内嵌访问 token，且对话中出现过明文密码。建议改用 PAT 并轮换密码；token 不要进文档、日志、截图。
5. **dependabot 待办**：TypeScript 7（等 `vue-tsc` 支持）、@types/node 26（等运行时升到 Node 26）。已关闭的 PR 会在新版本出现时自动重开。

## 7. 回滚与恢复

- 本次所有删除都是 `git push origin --delete`（未强推）；被删分支 tip：`feat/m1-2-practice-backend`=`2e7f0cb`、`chore/deps-pip-uv`=`b75f8c7`。
- 误删恢复：远端 `refs/pull/*/head` 仍在（PR 头引用不随分支删除消失），可用 `git fetch origin 'refs/pull/31/head:restore-feat-m1-2'` 拉回。
- `develop` 若要回到 #31 之前：`git revert -m 1 8fa9024`（推荐，保留历史）；`--force` 推送属禁止操作，需人工评审才可考虑。
