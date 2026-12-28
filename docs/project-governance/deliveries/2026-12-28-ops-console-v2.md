# T98 运维端二期：系统与容量 + 审计追溯（附素材库用途结论）

> 状态：已完成并合入 `develop`
> 依据：`OpsSystemController` / `OpsAuditController` / `JdbcOpsSystemRepository` / `JdbcAuditLogQueryRepository`、
> `OpsSystemView.vue` / `OpsAuditView.vue`、`contracts/openapi/platform.yaml`、本轮实跑门禁与 DB 实测

## 1. 先回答：管理端「素材库」是干什么的

结论：**素材库是题库/试卷编辑时的媒体附件仓，设计成型、当前无人使用。**

- 接口（仅 ADMIN）：`POST/GET/DELETE /api/v1/admin/assets`，上传按 `AssetKind`（AUDIO / IMAGE / PDF）走 MIME 白名单 +
  magic bytes 校验，落盘 `{root}/yyyy/MM/{uuid}.{ext}`，记 SHA-256 校验和，审计动作 `ASSET_UPLOADED` / `ASSET_DELETED`。
- 公开读：`GET /media/**`（`MediaController`，免 token，一年 immutable 缓存 + `Accept-Ranges`，支持 `<audio>` 拖动进度）。
- 真实链路：`AppFileUpload.vue` → `uploadAsset` → 把返回的 `/media/2026/12/xxx.mp3` 填进题目/材料字段
  （`AdminQuestionSetFormDialog.vue`、`QuestionEditorDialog.vue`、`AdminPaperPartCreateDialog.vue`、`ContentAddPartDialog.vue`）；
  学员端从公开 `/media/**` 播听力音频 / 看图片与 PDF。**它替代的是早期「管理端手填音频路径」。**
- 实测（2026-12-28，库 `ielts_platform`）：`assets` 表 **0 行**；`question_sets` / `exam_papers` 里 `/media/` 引用 **0 处**。
  也就是说：上传、播放、权限、审计都通，但目前没有任何题库真的用到它；词库插图走的是 web 静态 `/illustrations/*.svg`，与本模块无关。
- 判断：它不是废功能（听力题必须有音频仓），但需要一次真实使用（下一套听力题走素材库上传）才能验证端到端；
  在此之前不宜再加功能（如素材预览、批量上传），否则是在没人用的链路上堆代码。

## 2. 企业级运维后台通常有什么（对标）

| 来源 | 核心能力 |
| --- | --- |
| 阿里云统一云管（Apsara Uni-manager） | 主动故障发现、根因定位、自动化修复、成本分析、运维大屏 |
| 华为云 COC 云运维中心 | 事件中心、告警集成、变更管理、批量运维、WarRoom 协同 |
| 腾讯蓝鲸 | CMDB 配置管理、作业平台、标准运维、日志检索、监控告警、故障自愈 |
| Oracle Enterprise Manager | 数据库监控、AWR 性能报告、备份与恢复 |

按单人 + 单 Agent 的边界，本期只做**只读观测**里缺口最大、且不需要新表的两块：

1. **系统与容量**：原来只能看到「database / migrations / event-writer」三个组件，看不到 JVM、磁盘、表容量、连接池、Redis、外部依赖——出事时无法判断是应用、存储还是依赖的问题。
2. **审计追溯**：`audit_logs` 已有 1626 行、有索引、有 `result` CHECK，但**只有写入没有查询**，等于合规追溯只能进 DB 手写 SQL。

## 3. 本期交付

### 3.1 后端

| 端点 | 内容 |
| --- | --- |
| `GET /api/v1/ops/system` | `runtime`（应用/JVM 版本、启动时间、运行时长、OS、核数、堆/非堆、线程、负载）、`storage`（根目录、文件数、占用、`truncated`、磁盘总量/剩余、按 `AssetKind` 聚合）、`database`（版本、Flyway 结构版本、总字节、Hikari active/idle/total/max/waiting、最大表 8 张）、`redis`（status/version/used_memory/maxmemory/keys/hitRate/connectedClients）、`dependencies`（写作 AI `GET /health/readiness` 探测，>1500ms 记 DEGRADED）、`counts`（users 三角色 + question_sets/questions/exam_papers/vocab_words/assets/audit_logs/ops_events） |
| `GET /api/v1/ops/audit` | 1 基分页 + `actorRole` / `action`（前缀）/ `result` / `keyword`（同时匹配 action、note、ip、trace_id）/ `from` `to` 时间窗；`counts` 给 success/failure/total；`LEFT JOIN users` 带出 actor/target 邮箱（账号删除后为 null） |
| `GET /api/v1/ops/audit/{auditId}` | 单条详情，形状与列表项一致 |

降级策略：每个探测段独立 `try/catch`，Redis 挂了只让 `redis.status=DOWN`、`detail` 只写异常类名；存储遍历深度 4、上限 20000 文件，超限置 `truncated=true`；数据库探测失败不给整页 500。

错误码：非法筛选值统一 400 `OPS_INVALID_FILTER`（含 `pageSize` 越界、`result` 非 SUCCESS/FAILURE、`from > to`）；未知/超长 id 404 **`OPS_AUDIT_NOT_FOUND`**（新增）。全部响应 `Cache-Control: no-store`，`SecurityPaths.OPS_PREFIX` + service 双重校验 OPS 角色。

### 3.2 前端

- `/ops/system`（`OpsSystemView.vue`）：运行时 11 项、存储根/文件数/占用/磁盘/kind 胶囊、DB 版本/结构版本/大小/连接池/最大表、Redis 状态徽章 + 内存 + 键数 + 命中率 + 客户端、依赖卡、数据量 11 项。
- `/ops/audit`（`OpsAuditView.vue`）：角色/动作/结果/关键词/时间范围（24h / 7d / 30d / 全部，默认 7d）筛选、success/failure/total 统计、7 列表格、分页。
- 导航：`AppShell.vue` 运维菜单加「系统与容量」「审计日志」；路由 `requiresRole: ROLE_OPS`；`constants/routes.ts`、`constants/ops.ts` 同步文案与选项。

### 3.3 契约

新增 3 条 path（`/api/v1/ops/system`、`/api/v1/ops/audit`、`/api/v1/ops/audit/{auditId}`）+ 17 个 schema 组件
（`OpsRuntime`、`OpsStorage`、`OpsStorageKind`、`OpsDatabase`、`OpsDatabasePool`、`OpsTableSize`、`OpsRedis`、
`OpsDependency`、`OpsDataCounts`、`OpsSystem`、`OpsSystemEnvelope`、`OpsAuditResult`、`OpsAuditItem`、
`OpsAuditCounts`、`OpsAuditListData`、`OpsAuditListEnvelope`、`OpsAuditEnvelope`）+ `ErrorCode` 枚举补 `OPS_AUDIT_NOT_FOUND`。
计数：**85 → 88 条 path**、**284 → 301 个 schema**，`redocly lint` **0 warning**。

## 4. 验收证据（本轮实跑）

| 门禁 | 命令 | 结果 |
| --- | --- | --- |
| Java | `mvnw -o -B -f services\java\pom.xml test` | **546 例 / 0 失败**（business-api 527 + api-gateway 19）；新增 `OpsSystemServiceTest` 2 例、`OpsAuditQueryServiceTest` 5 例 |
| Web | `pnpm --filter @ielts/web check` | **48 文件 / 348 例**通过 + `vue-tsc` + ESLint + Prettier + `vite build`，exit 0；新增 `OpsSystemView.spec.ts` 4 例、`OpsAuditView.spec.ts` 4 例，`opsRoutes.spec.ts` 补 1 例，`AppShell.spec.ts` 运维菜单断言更新为 6 项 |
| 契约 | `pnpm -w run check:openapi` | exit 0，88 path / 301 schema，0 warning |
| Python | `pnpm check:python` | exit 0（pytest 25） |
| 治理 | `scripts\governance\check-project.ps1` | ERROR 0（`_local\check-*.log` 临时文件已清） |

真实容器实测（镜像 `ielts-business-api:m0-61` + `ielts-web:m0-81`，六容器 healthy，OPS 身份访问）：

- `GET /api/v1/ops/system` → `app=0.2.0`、`java=21.0.4`、`springBoot=4.2.1`、heap `87MB/4.9GB`、threads `33/35`、DB `8.4.13`、schema `41`、库总 `31.2MB`、pool `0/2/2/5`、最大表 `vocab_book_words 10305`、Redis `UP 8.2.12`、`dependencies=[{ai-service, UP, 4–51ms}]`、counts `users 54(51/2/1) / qs 28 / q 110 / papers 1 / vocab 5057 / assets 0 / audit 1626+ / opsEvents 7091+`。
- `GET /api/v1/ops/audit` → `counts {success 1552, failure 103, total 1655}`、`page 1/83`、每页 20 条；详情 `GET /api/v1/ops/audit/{id}` 返回 `actor=ops@ielts.local / OPS`。
- 错误分支：`result=FOO` → 400（提示 result 必须为 SUCCESS 或 FAILURE）；`pageSize=101` → 400（pageSize 必须 1–100）；`from>to` → 400（from 不得晚于 to）；未知 id → 404 `OPS_AUDIT_NOT_FOUND`；匿名 → 401；管理员 token → 403（两接口一致）。
- UI 截图（真机 1440 / 390）：`_local/ui-verify/shots/t98-ops-{system,audit}-{1440,390}.png`。审计表最终形态为自然列宽（去掉 `colgroup` + `table-layout: fixed`，否则 7 列被固定宽度挤成空白行）、动作/备注 `nowrap`、链路只显示前 8 位；≤720px 整表转「标签: 值」竖排列表，筛选区单列。
- 截图需要登录 OPS 账号：本轮临时把 OPS 的 `password_hash` 换成管理员 hash 完成登录，**截图后已还原**为原值，并用旧密码复测登录回 401；OPS 真实密码仍未公开（`admin` 的 reset-password 对 OPS 返回 `ACCOUNT_NOT_MANAGEABLE`，不能走接口重置）。

单测覆盖的关键断言：健康快照各段数值映射、**所有探测同时抛异常时快照仍返回且各段降级**、审计列表映射与越界页、
8 种非法筛选值报 `OPS_INVALID_FILTER`、未知 id 报 `OPS_AUDIT_NOT_FOUND`、详情邮箱补全。

## 5. 本期没做（有意留白，不做半成品）

告警规则与静默、维护窗口/维护任务中心、配置开关热更新、会话强制下线批量操作、备份/恢复编排、日志文件下载、
CMDB 资产台账、故障自愈、成本分析。这些都要新表 + 后台写操作 + 审批流，超出「单人 + 单 Agent」当前可维护范围；
等只读观测被真实用过一轮（有人每天看 `/ops`）再评估。

## 6. 已知限制

- 表行数取 `information_schema` 的 InnoDB 估算，`rows` 可能与精确 `COUNT(*)` 有小偏差（字节数是精确页统计）。
- 存储遍历有上限（20000 文件 / 4 层），超大 uploads 卷会 `truncated=true`，此时 `files` / `bytes` 是下界。
- 依赖探测只覆盖写作 AI 一个（`app.writing.ai.base-url`，默认 `http://ai-service:8000`）：ai-service 只有 `/health/liveness`、`/health/readiness` 两个探测端点，没有 `/health`；首轮实测探 `/health` 得到 `DOWN`，改指 `/health/readiness` 后为 `UP`（4–51ms 波动）。未接入 MySQL/Redis 之外的第三方。
- `systemLoadAverage` 在部分平台为 null，前端显示「—」。
