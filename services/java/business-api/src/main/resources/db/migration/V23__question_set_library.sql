-- V23__question_set_library.sql
-- Purpose: T45 administrator question-set library (merged library management page).
--   1. question_sets.source_label VARCHAR(64) NULL - optional per-set provenance label filled by
--      an administrator; NULL (or empty) means "follow the parent exam paper / no custom source".
--   2. instructions already exists on question_sets since V15 (VARCHAR(1000) NULL AFTER part_label)
--      and is deliberately NOT re-added here.
--
-- Rollback strategy (MySQL DDL is not transactional):
--   ALTER TABLE question_sets DROP COLUMN source_label;
--   Dropping the column discards administrator-filled per-set source labels; take a backup before
--   running on a shared environment.
--
-- Append-only: V1-V22 are not modified. No existing column semantics change; existing rows keep
-- source_label NULL so learners keep seeing the parent exam paper source label.

ALTER TABLE question_sets
    ADD COLUMN source_label VARCHAR(64) NULL AFTER difficulty;
