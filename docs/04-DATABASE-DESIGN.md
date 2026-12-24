# 04 — 数据库设计基线

## 1. 设计原则

- MySQL 是核心业务事实数据源。
- Java Business API 是核心 MySQL schema 的唯一读写者；Python AI 服务不直接访问核心业务表。
- 业务表使用明确主键、创建/更新时间。
- **没有租户**：数据归属只有两种视角——本人、管理员。禁止在业务表上加 `tenant_id`。
- 所有表和索引以真实查询模式为依据，不为"可能用到"无限建索引。
- 使用 Flyway 管理迁移，schema 变更全部经由迁移文件。
- UTC 存储时间；API 使用 ISO 8601。

## 2. 已建实体（V10–V12，已实测）

### 身份
- `users(id, email, password_hash, role, status, created_at, updated_at)`
  - `role` 只允许 `STUDENT` / `ADMIN`，由 CHECK 约束兜底，Java `enum UserRole` 镜像
  - `status` 只允许 `ACTIVE` / `DISABLED`
- `user_profiles(user_id, display_name, timezone, locale, created_at, updated_at)`
- `refresh_tokens(id, user_id, token_hash, family_id, expires_at, revoked_at, replaced_by, created_at)`

### 审计
- `audit_logs(id, actor_user_id, actor_role, action, target_user_id, result, ip_address, trace_id, created_at)`
  - `actor_user_id` / `target_user_id` **不设外键**：审计必须比账号活得久
  - 只记"谁对谁做了什么、结果如何"，绝不存密码、哈希、token、完整身份证

### 练习（V12，已实测）
- `question_sets(id, title, skill, level, content_version, license_status, created_at)`
  - `skill` ∈ `LISTENING/READING/WRITING/SPEAKING`，`license_status` ∈ `LICENSED/INTERNAL/UNRATED`，均由 CHECK 兜底
- `questions(id, question_set_id, seq, type, content_json, answer_json, explanation_json, created_at)`
  - `type` ∈ `SINGLE_CHOICE/TRUE_FALSE_NOT_GIVEN/SHORT_ANSWER`；`UNIQUE(question_set_id, seq)`；`fk → question_sets ON DELETE CASCADE`
  - 三个 JSON 列：`content_json={prompt,options[]}`、`answer_json={value}`、`explanation_json={text}`
- `practice_sessions(id, user_id, question_set_id, status, total_questions, correct_count, elapsed_seconds, started_at, submitted_at)`
  - `status` ∈ `IN_PROGRESS/SUBMITTED`；`correct_count/elapsed_seconds/submitted_at` 提交前为 NULL
  - `total_questions` 冗余落库：题目集后续改版也不影响已提交记录的可审计性
- `practice_answers(id, session_id, question_id, answer_json, is_correct, created_at)`
  - `UNIQUE(session_id, question_id)`：一次作答一题只有一行，重复提交不可能写出第二行


## 3. 规划中的实体（未创建，按阶段迁移）

V11 及以后，按任务实际需要建，不要提前批量建表。

### 学习数据
- `learning_goals(user_id, target_overall, target_listening, target_reading, target_writing, target_speaking, exam_date)`
- `vocabulary_items(id, lemma, phonetic, definition, example, audio_object_key, license_status)`
- `user_vocabulary(user_id, vocabulary_item_id, status, ease_factor, interval_days, due_at)`
- 练习四表已于 V12 落地，见上一节；新增练习内容只改数据，不改表结构

### 写作与 AI
- `writing_submissions(id, user_id, task_type, prompt_id, body, status, created_at)`
- `ai_tasks(id, user_id, task_type, business_id, idempotency_key, status, attempt_count, error_code, created_at, updated_at)`
- `ai_reports(id, task_id, model_provider, model_name, prompt_version, rubric_version, report_json, created_at)`
- `outbox_events(id, aggregate_type, aggregate_id, event_type, payload_json, status, created_at, published_at)`

### 运营
- `notifications(id, user_id, type, payload_json, read_at, created_at)`

## 4. 数据访问边界（取代原「多租户策略」）

| 访问者 | 能看到什么 | 怎么保证 |
|---|---|---|
| 学员 | 只有自己的数据 | 服务层从已验证身份取 `user_id`，**不接受前端传入的 user_id** |
| 管理员 | 全部学员数据 | 路径 + 服务层双重校验 `ADMIN`，每次访问写审计 |
| 系统任务 | 任务所需的最少数据 | 内部身份，不暴露到公网接口 |

三条硬规则：

1. 任何按用户查询的 SQL，`user_id` 必须来自认证上下文，不能来自请求参数。
2. 管理员接口一律走 `/api/v1/admin/**`，返回**专用 DTO**，不直接返回实体，敏感字段默认脱敏。
3. 列表接口必须有分页上限（默认 20，最大 100），导出接口单独限流与限额。

## 5. 索引基线

- `users(email)` 唯一
- `users(role, created_at)`：管理员按角色分页列学员
- `users(status, created_at)`：管理员按状态筛选 + 创建时间排序（V11 建，InnoDB 二级索引隐式带主键 `id`，等价于 `(status, created_at, id)`）
- `users(last_login_at)`：按最近登录排序（V11 建）
- `refresh_tokens(token_hash)` 唯一；`(user_id, expires_at)`；`(family_id)`
- `audit_logs(actor_user_id, created_at)`、`(target_user_id, created_at)`、`(created_at)`
- `question_sets(skill, created_at)`：列表按技能筛选 + 创建时间排序（V12 建）
- `questions(question_set_id, seq)` 唯一：按题号稳定出题（V12 建）
- `practice_sessions(user_id, started_at)`：学员自己的历史记录（V12 建）；`(question_set_id)` 供内容侧统计
- `practice_answers(session_id, question_id)` 唯一：一次作答一题一行（V12 建）

时间列统一 `DATETIME(3)`（毫秒精度，应用层用 `Instant` 直读），不用 `TIMESTAMP`。T14-3 已按 `EXPLAIN` 复核：上述索引互不重复，不需要增删。V12 的练习表沿用同一口径：`practice_sessions(user_id, started_at)` 已覆盖"按学员取最近练习"，无需再单独建 `(user_id)`。

后续表的索引必须由 EXPLAIN、数据量和压测验证，不预先堆砌。

## 6. 迁移要求

- 每个迁移文件唯一递增版本；**V1–V10 已冻结**，一旦部署到任何共享环境只增不改。
- 迁移内不写业务种子数据；管理员账号由受控运维脚本创建。
- 生产变更优先 expand-and-contract，避免一次发布同时破坏旧版本。
- 删除列/表必须先确认无旧代码依赖并有备份。
- 大表变更评估锁表与在线 DDL 风险。

## 7. 数据保留与删除

需要产品/法务确认后落到具体期限：

- 账户注销后数据保留期限；
- AI 作文/录音保留期限；
- 审计日志保留期限（建议不少于 6 个月）；
- 备份中的删除传播策略；
- 用户导出与删除流程。
