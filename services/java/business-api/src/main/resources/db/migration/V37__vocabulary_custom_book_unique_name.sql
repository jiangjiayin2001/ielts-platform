-- V37__vocabulary_custom_book_unique_name.sql
-- Purpose: 学员自建词书（T71）。V36 已经建好 owner_user_id 列与 idx_vocab_books_owner 索引，
-- 但「同一学员的书名唯一」只靠应用层先查再插会有并发窗口（两个请求同时通过检查）。
-- 这里补一条数据库级唯一键兜底，不新增任何业务列。
--
-- 为什么不是 (owner_user_id, name) 上的普通 CHECK：
--   * 管理端后台建的书 owner_user_id 为 NULL、built_in = 0，也要能被学员看到并编辑，
--     所以不能用「built_in = 0 必须有 owner」的 CHECK 约束；
--   * MySQL 唯一索引允许多行 NULL，因此平台/管理端词书（owner = NULL）互不冲突，
--     只有同一 owner 下的重名才会被拦，正好是需要的语义。
--
-- 兼容性：现有数据里 owner_user_id IS NULL 的行不受影响；学员自建书此前不存在。
-- Rollback strategy:
--   ALTER TABLE vocab_books DROP INDEX uk_vocab_books_owner_name;
--
-- Append-only: V1-V36 are not modified.

ALTER TABLE vocab_books
    ADD UNIQUE KEY uk_vocab_books_owner_name (owner_user_id, name);
