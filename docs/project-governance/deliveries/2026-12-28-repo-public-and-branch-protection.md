# 仓库转 Public + 分支保护落地（GitHub 平台侧）

> 状态：已完成
> 依据：GitHub REST API 原始响应（`/repos/{owner}/{repo}`、`/branches/{develop,main}/protection`）、全历史 155 个提交的密钥特征扫描（`git grep -l -E`）、匿名 HTTP 探测

## 1. 结论先行

| 项 | 改前 | 改后 |
| --- | --- | --- |
| 仓库可见性 | `private` | **`public`**（API 回读 `visibility=public`，匿名 `GET /repos/...` 返回 200） |
| `develop` 保护 | 无（`GET .../protection` 返回 **403**） | 已生效，`protected=true`，`GET` 返回 **200** |
| `main` 保护 | 无 | 已生效，`protected=true` |
| 本地 `pre-push` 钩子 | 拦直接推 `develop` | 保留，作为第二道防线（平台侧才是硬约束） |

## 2. 为什么之前「点不了」

不是权限问题，也不是没勾选：**私有仓库 + GitHub Free 套餐下，分支保护与 Rulesets 都不开放**。原始响应：

```
GET /repos/jiangjiayin2001/ielts-platform/branches/develop/protection   → 403
GET /repos/jiangjiayin2001/ielts-platform/rulesets                      → 403
{"message":"Upgrade to GitHub Pro or make this repository public to enable this feature."}
```

同一时刻 token 身份与权限已是最足：`/user` = `jiangjiayin2001`（仓库所有者），`permissions.admin=true`，scope `gist, repo, workflow`。所以唯一解法只有「升 Pro」或「转 public」，本次按用户决定走转 public。

## 3. 转公开前的密钥审计（先扫后转）

对**全部 155 个提交**逐个 revision 做 `git grep -l`，8 类特征全量扫描，结果：

| 特征 | 命中 |
| --- | --- |
| GitHub token（`ghp_` / `gho_` / `ghs_` / `github_pat_`） | 0 |
| AWS 密钥（`AKIA…` / `aws_secret_access_key`） | 0 |
| 私钥块（`-----BEGIN … PRIVATE KEY-----`） | 0 |
| OpenAI 风格密钥（`sk-…`） | 0 |
| 带口令的连接串（`mysql://user:pwd@`） | 0 |
| 用户真实口令片段、个人邮箱片段 | 0 / 0 |
| JWT 字面量 | 146，全部位于 `contracts/openapi/platform.yaml`，是 OpenAPI 示例 token，非真实凭据 |

配套事实：

- 仓库里**只有** `.env.example` 与 `apps/web/.env.example`，且模板首行即写明「Never place passwords, tokens, or API keys in this file」；真实密钥走 `./secrets/` 文件挂载（已被 gitignore，`git ls-files` 无 `secrets/` 任何条目）。
- `compose.yaml` 用 `MYSQL_ROOT_PASSWORD_FILE: /run/secrets/mysql_root_password` 与 `secrets: file: ./secrets/…`，不含明文口令。
- 仓库自带 `scripts/security/check-secret-leaks.ps1` 等三个密钥检查脚本，可复跑。

结论：历史与工作区都**没有真实凭据**，转 public 不会泄露密钥。

## 4. 已写入的分支保护参数（`develop` 与 `main` 相同）

| 规则 | 值 | 效果 |
| --- | --- | --- |
| Require a pull request before merging | 开，**必需批准数 0** | 禁止直接推；单人仓库不做自我批准硬卡（GitHub 不允许自我批准，设 1 会把自己锁死） |
| Dismiss stale approvals | 开 | 新提交使旧批准失效 |
| Require status checks | `Web`、`Java`、`Python`、`OpenAPI`，`strict=true` | 四作业全绿才可合并，且须与基分支同步 |
| Require conversation resolution | 开 | 未解决的评论阻断合并 |
| Include administrators | 开 | **管理员同受约束**，Agent 也不能绕过 |
| Allow force pushes | 关 | 禁强推 |
| Allow deletions | 关 | 禁删分支 |

## 5. 影响与代价（如实记录）

- 合并只能走 PR：`git push origin develop` 现在会被平台直接拒绝（此前只是本地钩子拒绝），必须开 PR 后由 CI 四作业证明再合并。
- 单人仓库的「0 批准」是有意选择：保留 PR 流程与 CI 门禁，不引入无法自我完成的评审环节。
- 公开后提交作者邮箱（`2578971964@qq.com`）对全网可见，这是转 public 的固有代价。
- 仓库无 `LICENSE` 文件，公开状态默认「保留所有权利」，他人不可合法复用；如需开源授权需另行添加。
- OpenAPI 示例里含演示口令与示例 JWT；演示账号（`admin@ielts.local` 等）只存在于本机部署与种子数据，不对公网暴露。

## 6. 回滚

```powershell
# 保护规则回滚（逐个分支）
curl -X DELETE -H "Authorization: Bearer $tok" `
  https://api.github.com/repos/jiangjiayin2001/ielts-platform/branches/develop/protection
# 可见性回滚
curl -X PATCH -H "Authorization: Bearer $tok" -H "Content-Type: application/json" `
  -d '{"private":true}' https://api.github.com/repos/jiangjiayin2001/ielts-platform
```

转回 private 后分支保护会随之失效（回到 403），这点无法绕过，除非升 Pro。

## 7. 验证方式（可复现）

1. `GET /repos/jiangjiayin2001/ielts-platform` → `visibility=public`；
2. `GET /repos/jiangjiayin2001/ielts-platform/branches` → `develop`、`main` 均 `protected=true`；
3. `GET .../branches/develop/protection` → 200，字段与第 4 节表格一致；
4. 匿名 `GET https://github.com/jiangjiayin2001/ielts-platform` → 200；
5. 本文件自身经 PR 走四检查合并，即为「规则生效且不阻断正常工作」的实测。
