-- V36__vocabulary_book_selection.sql
-- Purpose: 词书选择业务重做（T64）。产品要求：进入背单词必须先有「有效学习词书」，
-- 支持多本词书同时学习、每本书独立计划、独立的复习配额与题型开关，并禁止在未选书时
-- 落回默认词书静默开课。
--
-- 背景（改之前的行为）：
--   * vocab_settings 每用户至多一行 is_active=1，其余行只是「曾添加过」。
--   * VocabularyStudyService 用 selectEffectiveBookId = 当前 active 词书，取不到时回落
--     「sort_order 最小的词书」；因此学员从未选书、或把书全删光，仍然会拿到默认词书的
--     新词队列，产品上表现为「没选词书也能直接背单词」。
--   * 新词与复习共用一个队列上限（new_per_day），到期复习会挤占当天新词额度。
--
-- 改动：
--   1. vocab_books 增加 exam_type（适用考试）与 owner_user_id（用户自建词书归属；
--      预设词书为 NULL）。difficulty 直接复用已有 level 列，不重复建字段。
--   2. vocab_settings 从「一本 active」改为「一行 = 一本已选词书」：
--      * selected_at 记录选择时间，用于「我的词书」排序；
--      * review_per_day 独立于 new_per_day（Anki / Vocab-Study 均为两道独立配额）；
--      * listen_enabled / spelling_enabled 保存题型开关，进入学习不再每次重设；
--      * study_scope 限定一本书的学习范围（ALL / UNLEARNED / FAVORITES）。
--   3. is_active 语义收窄为「当前默认词书」，只影响统计与首页口径，不再决定能否学习；
--      是否「已选择」由 vocab_settings 里是否存在该行决定。
--
-- 兼容性：
--   * 已有 vocab_settings 行全部补 selected_at = created_at，语义与旧「已添加」一致；
--   * 已经有 active 词书的学员不受影响；从未选书的学员此后会被入口校验拦下（409），
--     由前端引导到词书选择页。
--
-- Rollback strategy (MySQL DDL is not transactional):
--   ALTER TABLE vocab_settings
--     DROP COLUMN study_scope, DROP COLUMN spelling_enabled, DROP COLUMN listen_enabled,
--     DROP COLUMN review_per_day, DROP COLUMN selected_at;
--   ALTER TABLE vocab_books DROP COLUMN owner_user_id, DROP COLUMN exam_type;
--   Dropping loses per-book review quotas and type toggles; back up first on shared envs.
--
-- Append-only: V1-V35 are not modified.

ALTER TABLE vocab_books
    ADD COLUMN exam_type VARCHAR(24) NOT NULL DEFAULT 'IELTS'
        COMMENT '适用考试，如 IELTS' AFTER level,
    ADD COLUMN owner_user_id CHAR(36) NULL
        COMMENT '用户自建词书的拥有者；预设词书为 NULL' AFTER built_in,
    ADD KEY idx_vocab_books_owner (owner_user_id, created_at);

ALTER TABLE vocab_settings
    ADD COLUMN review_per_day INT NOT NULL DEFAULT 200
        COMMENT '每日复习上限（与 new_per_day 独立）' AFTER new_per_day,
    ADD COLUMN listen_enabled TINYINT(1) NOT NULL DEFAULT 1
        COMMENT '是否开启听音练习' AFTER target_retention,
    ADD COLUMN spelling_enabled TINYINT(1) NOT NULL DEFAULT 1
        COMMENT '是否开启拼写练习' AFTER listen_enabled,
    ADD COLUMN study_scope VARCHAR(16) NOT NULL DEFAULT 'ALL'
        COMMENT '学习范围：ALL 全部 / UNLEARNED 仅未学 / FAVORITES 仅生词本' AFTER spelling_enabled,
    ADD COLUMN selected_at DATETIME(3) NULL
        COMMENT '该书被加入学习的时间，用于「我的词书」排序' AFTER is_active;

UPDATE vocab_settings
SET selected_at = created_at
WHERE selected_at IS NULL;

-- 复习配额上限做一个 DB 侧兜底，避免应用层漏校验写入 0 或极大值。
ALTER TABLE vocab_settings
    ADD CONSTRAINT ck_vocab_settings_review_per_day
        CHECK (review_per_day BETWEEN 20 AND 1000),
    ADD CONSTRAINT ck_vocab_settings_study_scope
        CHECK (study_scope IN ('ALL', 'UNLEARNED', 'FAVORITES'));
