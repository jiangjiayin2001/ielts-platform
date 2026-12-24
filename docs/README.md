# docs 导航（唯一入口）

> 先看这一页。下面每篇文档都标明**状态**，状态决定你能不能信它。
>
> - **有效**：与当前代码一致，可作为实现依据
> - **冻结**：已评审通过、后续按它实现，改动需走 ADR 或新 PR
> - **规划**：目标描述，尚未实现，不要当成现状
> - **历史**：M0 阶段存档，只读，可能包含与现状矛盾的内容

## 一、按你的目的找文档

| 我想…… | 看这篇 | 状态 |
|---|---|---|
| 知道这个项目要做什么、给谁做 | [01-PROJECT-CHARTER.md](01-PROJECT-CHARTER.md) | 规划 |
| 知道产品有哪些功能、验收标准 | [02-PRD.md](02-PRD.md) | 规划 |
| 知道系统怎么分层、服务怎么切 | [03-ARCHITECTURE.md](03-ARCHITECTURE.md) | 有效 |
| 知道表怎么设计 | [04-DATABASE-DESIGN.md](04-DATABASE-DESIGN.md) | 有效（M1 表以 [ADR 0003](adr/0003-auth-token-strategy.md) 与 T02 迁移为准） |
| 写接口、对齐字段与错误码 | [05-API-CONTRACTS.md](05-API-CONTRACTS.md) | **冻结**（唯一事实源是 `contracts/openapi/platform.yaml`） |
| 查安全红线（鉴权、日志、密钥） | [06-SECURITY.md](06-SECURITY.md) | 有效 |
| 把本地环境跑起来 | [07-DEV-ENVIRONMENT.md](07-DEV-ENVIRONMENT.md) | 有效 |
| 部署到阿里云 | [08-ALIYUN-DEPLOYMENT.md](08-ALIYUN-DEPLOYMENT.md) | 规划 |
| 设计异步任务 / AI 工作流 | [09-ASYNC-AI-WORKFLOWS.md](09-ASYNC-AI-WORKFLOWS.md) | 规划 |
| 知道测试要求与门禁 | [10-TESTING-QUALITY.md](10-TESTING-QUALITY.md) | 有效 |
| 知道先做哪一步、做到哪了 | [11-ROADMAP.md](11-ROADMAP.md) + [backlog/board.md](backlog/board.md) | 规划 / **有效（看板是状态唯一源）** |
| 让多个 AI agent 协作开发 | [12-MULTI-AGENT-WORKFLOW.md](12-MULTI-AGENT-WORKFLOW.md) | 有效 |
| 定分支、环境、发布规则 | [13-BRANCHING-AND-ENVIRONMENTS.md](13-BRANCHING-AND-ENVIRONMENTS.md) | 有效 |
| 查某个技术决策为什么这么定 | [adr/](adr/)（0001–0003） | **冻结** |
| 接一个具体开发任务 | [backlog/board.md](backlog/board.md) → 对应任务卡 | 有效 |

## 二、目录结构

```text
docs/
├── README.md                           # 本页：导航
├── 01-PROJECT-CHARTER.md               # 产品：章程
├── 02-PRD.md                           # 产品：需求
├── 03-ARCHITECTURE.md                  # 架构：分层与服务边界
├── 04-DATABASE-DESIGN.md               # 架构：数据模型
├── 05-API-CONTRACTS.md                 # 架构：API 约定（冻结）
├── 06-SECURITY.md                      # 工程：安全红线
├── 07-DEV-ENVIRONMENT.md               # 工程：本地环境
├── 08-ALIYUN-DEPLOYMENT.md             # 工程：部署
├── 09-ASYNC-AI-WORKFLOWS.md            # 架构：异步与 AI 工作流
├── 10-TESTING-QUALITY.md               # 工程：测试与质量
├── 11-ROADMAP.md                       # 产品：路线图
├── 12-MULTI-AGENT-WORKFLOW.md          # 流程：多 agent 协作
├── 13-BRANCHING-AND-ENVIRONMENTS.md    # 流程：分支与环境
├── adr/                                # 架构决策记录（0000 模板 + 0001–0003）
├── backlog/                            # 任务看板与任务卡（状态唯一源）
└── milestones/                         # M0 历史归档（只读）
```

## 三、谁可以改哪篇

| 文档 | 写权限 |
|---|---|
| `01`、`02`、`11` | 主控（L1），改前需用户确认范围 |
| `03`、`04`、`05`、`09` | 架构车道（A1）；`05` 已冻结，改动等同改契约 |
| `adr/**` | 架构车道（A1），新增编号递增，不得改已 Accepted 的决策正文（只能追加 Superseded 说明） |
| `06`、`07`、`08`、`10`、`13` | 工程/DevOps 车道（D1） |
| `12` | 主控（L1） |
| `backlog/board.md` | **只有 L1** |
| `backlog/*.md` 任务卡 | L1 起草，执行 agent 只读 |
| `milestones/**` | 只读归档，不再更新 |

## 四、约定

1. **不新增编号文档**：14 及以后不再平铺，新主题进 `adr/`（决策）或 `backlog/`（任务）；确需新文档时先在本页登记。
2. **单事实源**：接口以 `contracts/openapi/platform.yaml` 为准，任务状态以 `backlog/board.md` 为准，技术选型以 `adr/` 为准。三处之外的表述一律视为说明性文字。
3. **文档与代码同 PR**：改行为必须同步改文档，否则 PR 不通过评审。
4. **历史不动**：`milestones/` 下的 M0 报告保持原样，作为审计留痕；其中的"当前状态"描述一律不代表现状。
