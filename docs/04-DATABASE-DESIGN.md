# 04 — 数据库设计基线

## 1. 设计原则

- MySQL 作为核心业务事实数据源。
- Java Business API 是核心 MySQL schema 的唯一读写者；Python AI 服务不直接访问核心业务表。
- 业务表使用明确主键、创建/更新时间、必要的软删除字段。
- 多租户业务数据包含 `tenant_id`。
- 所有表和索引以真实查询模式为依据，不为“可能用到”无限建索引。
- 使用 Flyway 管理迁移，并保持所有 schema 变更由 Flyway 统一管理。
- UTC 存储时间；API 使用 ISO 8601。

## 2. 初步实体

### 身份与租户
- `users(id, email, password_hash, status, created_at, updated_at)`
- `user_profiles(user_id, display_name, timezone, locale, ...)`
- `tenants(id, name, type, status, created_at)`
- `tenant_memberships(id, tenant_id, user_id, status, joined_at)`
- `roles(id, tenant_id, code, name)`
- `permissions(id, code, description)`
- `role_permissions(role_id, permission_id)`
- `membership_roles(membership_id, role_id)`

### 学习数据
- `learning_goals(id, tenant_id, user_id, target_overall, target_listening, target_reading, target_writing, target_speaking, exam_date)`
- `vocabulary_items(id, source_id, lemma, phonetic, definition, example, audio_object_key, license_status)`
- `user_vocabulary(id, tenant_id, user_id, vocabulary_item_id, status, ease_factor, interval_days, due_at)`
- `question_sets(id, tenant_id, title, skill, level, content_version, license_status)`
- `questions(id, tenant_id, question_set_id, type, content_json, answer_json, explanation_json)`
- `practice_sessions(id, tenant_id, user_id, skill, started_at, submitted_at, score_summary_json)`
- `practice_answers(id, tenant_id, session_id, question_id, answer_json, is_correct, time_spent_ms)`

### 写作与 AI
- `writing_submissions(id, tenant_id, user_id, task_type, prompt_id, body, status, created_at)`
- `ai_tasks(id, tenant_id, user_id, task_type, business_id, idempotency_key, status, attempt_count, error_code, created_at, updated_at)`
- `ai_reports(id, tenant_id, task_id, model_provider, model_name, prompt_version, rubric_version, report_json, created_at)`
- `outbox_events(id, aggregate_type, aggregate_id, event_type, payload_json, status, created_at, published_at)`

### 审计与运营
- `audit_logs(id, tenant_id, actor_user_id, action, resource_type, resource_id, result, trace_id, created_at)`
- `notifications(id, tenant_id, user_id, type, payload_json, read_at, created_at)`

以上是逻辑起点，不是要求一次性创建所有表。每阶段只迁移当前需要的表。

## 3. 多租户策略

首期采用共享数据库、共享 Schema、业务表按需增加 `tenant_id`：
- 用户可有个人空间租户；
- 用户可加入一个或多个机构租户；
- 每次请求建立明确的 tenant context；
- tenant context 必须从已验证身份与成员关系解析；
- 前端传入 tenantId 仅可作为选择上下文的请求参数，服务端必须验证成员资格；
- 所有查询、更新、删除都必须限制 tenant 范围。

平台级公共词库等数据可以不含 tenant_id，但必须在设计文档中标明为公共只读资源，并控制授权来源。

## 4. 索引基线

按查询路径评估，例如：
- `tenant_memberships(tenant_id, user_id, status)` 唯一/组合索引
- `user_vocabulary(tenant_id, user_id, due_at)`
- `practice_sessions(tenant_id, user_id, started_at)`
- `ai_tasks(tenant_id, user_id, status, created_at)`
- `outbox_events(status, created_at)`

最终索引必须由 EXPLAIN、数据量和压测验证。

## 5. 迁移要求

- 每个迁移文件有唯一递增版本。
- 迁移可重复部署，遵守所选迁移工具规范。
- 生产变更优先采用 expand-and-contract，避免一次发布同时破坏旧版本。
- 删除列/表必须先确认无旧代码依赖并有备份。
- 大表变更需评估锁表与在线 DDL 风险。

## 6. 数据保留与删除

需要产品/法务确认：
- 账户注销后数据保留期限；
- AI 作文/录音保留期限；
- 审计日志保留期限；
- 备份中的删除传播策略；
- 用户导出与删除流程。
