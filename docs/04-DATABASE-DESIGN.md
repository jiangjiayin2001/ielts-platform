# 04 — 数据库设计基线

> 状态：有效
> 依据：实际代码、Flyway 迁移、`contracts/openapi/platform.yaml`、自动化测试
> 最后核对：2026-12-26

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
- `learning_goals(user_id, target_overall, target_listening, target_reading, target_writing, target_speaking, exam_date)`（V17 已建，接口 `GoalsController` 已接；2026-12-26 实测库中 1 行）
- 词汇模块现行 **10 张表**（V16–V36 建 11 张，`V38` 删掉 `vocab_progress`；`V37` 只给学员自建词书加 `(owner_user_id, name)` 唯一键，不新增表），见 §3.1；早期规划的 `vocabulary_items` / `user_vocabulary` 没有建，以实际表名 `vocab_words` / `vocab_reviews` 为准
- 练习四表已于 V12 落地，见上一节；新增练习内容只改数据，不改表结构

### 3.1 词汇模块实际表结构（V41 实测，`information_schema` 核对，2026-12-27；全库 24 张业务表）

词书选择业务依赖下面 5 张表，其余 5 张（`vocab_words`、`vocab_book_words`、`vocab_answer_logs`、`vocab_favorites`、`vocab_folders`、`vocab_tags`、`vocab_word_tags` 中的词库/生词本/标签部分）属于词库、生词本与标签，不在选择流程里改结构；`vocab_progress` 已于 `V38` 删除。

- `vocab_books` — 词书
  - `id`、`slug`（唯一）、`name`、`description`、`level`、`exam_type`（V36 加，默认 `IELTS`）、`source`、`sort_order`、`built_in`、`owner_user_id`（V36 加，`NULL` = 预设词书，非空 = 学员自建）
  - 索引：`uk_vocab_books_slug(slug)`、`idx_vocab_books_sort(sort_order, name)`、`idx_vocab_books_owner(owner_user_id, created_at)`
- `vocab_book_words(book_id, word_id)` — 词书与单词的 M:N 关联，同一个单词可以同时属于多本词书
- `vocab_settings` — **每本词书一份学习计划**，不是每用户一份
  - 主键 `(user_id, book_id)`：一个用户对一本书只有一行计划，重复写不会产生第二条
  - `new_per_day`（默认 15，服务层 5–200）、`review_per_day`（默认 200，`CHECK 20–1000`）、`target_retention`（默认 0.9）、`listen_enabled`、`spelling_enabled`（默认 1）
  - `study_scope`（V36 加，`CHECK IN ('ALL','UNLEARNED','FAVORITES')`，默认 `ALL`）
  - `is_active`：仅表示「统计口径的默认书」，**不影响能不能学**；`selected_at`（V36 加）：本书记录被选中的时间；`deselected_at`（V39 加）：非空 = 已取消选择（软删除），行与计划数字保留，重选时清回 NULL
- `vocab_reviews` — 用户单词学习状态（SM-2 风格调度）
  - `UNIQUE(user_id, word_id)`：同一用户同一单词**只有一行**状态，因此不可能为同一个词生成两条学习记录
  - `state`、`stability`、`difficulty`、`reps`、`lapses`、`wrong_count`、`correct_streak`、`last_wrong_at`、`last_review_at`、`due_at`
  - 索引：`uk_vocab_reviews_user_word(user_id, word_id)`、`idx_vocab_reviews_user_due(user_id, due_at)`
- ~~`vocab_progress`~~ — **已于 `V38`（T79 / ADR 0008）删除**。V16 旧 SRS 表（`stage` 0–5 + `next_review_at`），自 V27 起不再写入、长期 0 行；读它的 `/vocabulary/progress`、`/vocabulary/today` 两个端点同批删除。学习进度以 `vocab_reviews` 为唯一真相

三条与业务强相关的口径（改动前先读）：

1. **已掌握**只有一个定义：`stability >= 21.0` 天，由 `VocabularyMastery.STABILITY_DAYS` 单点提供，SQL 里不再写字面量 21。
2. **取消选择 = 删该书的 `vocab_settings` 行**，`vocab_reviews` / `vocab_answer_logs` 不动，所以重新选回来进度还在；代价是再次选回时计划回到默认值（15/200/0.9），若产品要求"记住上次计划"，需要给计划行加软删除列而不是物理删除。
3. **书级统计按并集算**：已学/已掌握/待复习都是 `vocab_reviews JOIN vocab_book_words WHERE book_id ∈ 所选书`，不是从 `is_active` 那一本单独算；因此多选词书时数字是合计，不会互相覆盖。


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

- 每个迁移文件唯一递增版本；**V1–V41 已部署并冻结**，一旦部署到任何共享环境只增不改（`V18`/`V19` 为历史空号，不补占位文件）。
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
