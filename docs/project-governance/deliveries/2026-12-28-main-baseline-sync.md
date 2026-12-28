# main 基线对齐 develop（151 提交，PR #40）

> 状态：已完成
> 依据：`git merge-base --is-ancestor`、`git rev-list --count origin/main..origin/develop`、`git rev-parse origin/<branch>^{tree}`、`git merge-tree`、GitHub API（`pulls/40`、`commits/<sha>/check-runs`）

## 1. 结论先行

| 项 | 改前 | 改后 |
| --- | --- | --- |
| `main` 头部 | `144026d` | **`d187354`**（`merge: PR #40`） |
| `main` 落后 `develop` | **151** 提交 | **0** |
| 两支内容差异 | 1108 个文件 | `git diff main develop` **为空** |
| 树哈希 | `main=3c1ebf9` / `develop=c131ca7` | **两支同为 `c131ca7`** |
| 提交关系 | `0 / 151` | `1 / 0`（main 只多一个合并提交） |

## 2. 为什么判定可以安全对齐

对齐不是「看起来像」，是四条判据都过：

1. `git merge-base --is-ancestor origin/main origin/develop` → **真**：`main` 完全是 `develop` 的祖先，反向提交数为 0，不存在 main 独有的代码；
2. `git merge-tree <base> origin/main origin/develop` → **无冲突标记**；
3. 落后的 151 个提交在 `develop` 上已连续通过四次 CI（最近一次 PR #39 四作业全绿）；
4. 合并走的是 PR，分支保护未被绕过。

## 3. 执行过程

| 步骤 | 动作 | 结果 |
| --- | --- | --- |
| 1 | 开 PR #40（head=`develop`，base=`main`） | 151 提交 / 1108 文件 |
| 2 | 等 CI 四作业 | `Web` `Java` `Python` `OpenAPI` 全 success，`mergeable_state=clean` |
| 3 | merge commit 合并（未 squash、未强推） | `d187354`（父为 `144026d` 与 `be60432`） |
| 4 | 回读树与差异 | 两支树同为 `c131ca7`，`git diff` 空 |

## 4. 有意留白：版本号没动

`0.1.0-SNAPSHOT` / `0.1.0` 与 **5 处构建耦合**，改版本号必须同步改这 5 处并重跑镜像构建，因此不在「同步」里夹带：

| 位置 | 内容 |
| --- | --- |
| `services/java/pom.xml` L16 | 项目版本 `0.1.0-SNAPSHOT` |
| `services/java/api-gateway/pom.xml` L10 | parent 版本 `0.1.0-SNAPSHOT` |
| `services/java/business-api/pom.xml` L10 | parent 版本 `0.1.0-SNAPSHOT` |
| `services/java/api-gateway/Dockerfile` L20 | 硬编码 `api-gateway-0.1.0-SNAPSHOT.jar` |
| `services/java/business-api/Dockerfile` L20 | 硬编码 `business-api-0.1.0-SNAPSHOT.jar` |

另外 6 处纯元数据版本（`apps/web/package.json`、`services/ai-service/pyproject.toml`、`uv.lock`、根 `package.json`、`contracts/openapi/platform.yaml` 的 `info.version`、`infra/helm/…/Chart.yaml`）也一并留待发版统一，避免半改状态。

正式发版时按 Git Flow 走 `release/vX.Y.Z`：一次改完上述 11 处 → PR 合 `main` → 打 tag `vX.Y.Z`（会触发 `release.yml`：复用 CI 后 `gh release create --generate-notes`）→ 再把 `main` 合回 `develop`。

## 5. 影响与回滚

- 影响：`main` 从此与 `develop` 内容一致，可以真正作为「当前可运行基线」；日常开发仍在 `develop`。
- 正常节奏下 `main` 会周期性地落后 `develop`（本文档自身提交后就落后 1 个），这是发版节奏的正常表现，不是漂移。
- 回滚：`main` 已受保护（禁强推），**不能**直接把引用指回 `144026d`；如需回退，只能再开一个 PR 把 `main` 反向合并回旧状态，或临时改保护设置后强推——两条路都会在 PR 记录里留痕，不做静默回滚。

## 6. 复现命令

```powershell
git fetch --prune origin
git merge-base --is-ancestor origin/main origin/develop; $LASTEXITCODE   # 0
git rev-list --count origin/main..origin/develop                        # 0
git rev-parse origin/main^{tree}; git rev-parse origin/develop^{tree}   # 同一个哈希
git diff --stat origin/main origin/develop                             # 空
git rev-list --left-right --count origin/main...origin/develop         # 1  0
```
