-- V20__question_set_metadata.sql
-- Purpose: add drill-list metadata to question_sets (V12/V13/V15 untouched):
--   1. scene         - optional free-text scene tag (日常生活 / 旅游 / 作业讨论 / 人文社科 ...).
--   2. difficulty    - optional EASY / MEDIUM / HARD check-constrained label, NULL allowed.
--   3. published     - whether the set is visible to learners; existing rows stay visible (DEFAULT TRUE).
--   4. sort_order    - ordering inside one paper / standalone drill group (DEFAULT 0).
--   5. updated_at    - last modification time (UTC) exposed as {@code updatedAt} by the admin
--      question-set list/PATCH; existing rows are seeded from created_at and the column default
--      keeps legacy INSERT statements (which do not name it) working.
--   6. idx_question_sets_published (published, skill, sort_order) supports the learner drill list
--      query (published filter + skill + stable ordering).
--   7. Backfill scene for the four Listening Parts and three Reading Passages of the existing
--      self-made mock paper ('自编模拟卷 1 · 完整一套') by looking the paper up by title; no UUID is
--      hard-coded. Writing / Speaking keep scene NULL.
--
-- Rollback strategy (MySQL DDL is not transactional; execute in reverse order):
--   ALTER TABLE question_sets
--       DROP INDEX idx_question_sets_published,
--       DROP CHECK ck_question_sets_difficulty,
--       DROP COLUMN updated_at,
--       DROP COLUMN sort_order,
--       DROP COLUMN published,
--       DROP COLUMN difficulty,
--       DROP COLUMN scene;
--   Dropping the columns also discards the backfilled scene values; take a backup before running
--   on a shared environment.
--
-- Append-only: V1-V19 are not modified. No existing column semantics change.

ALTER TABLE question_sets
    ADD COLUMN scene      VARCHAR(32) NULL AFTER audio_url,
    ADD COLUMN difficulty VARCHAR(16) NULL AFTER scene,
    ADD COLUMN published  BOOLEAN     NOT NULL DEFAULT TRUE AFTER difficulty,
    ADD COLUMN sort_order INT         NOT NULL DEFAULT 0 AFTER published,
    ADD COLUMN updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) AFTER created_at,
    ADD CONSTRAINT ck_question_sets_difficulty
        CHECK (difficulty IS NULL OR difficulty IN ('EASY', 'MEDIUM', 'HARD')),
    ADD KEY idx_question_sets_published (published, skill, sort_order);

-- Seed existing rows so the admin list does not report the migration time as their last change.
UPDATE question_sets SET updated_at = created_at;

-- Listening Part 1..4 of the self-made mock paper: daily life / travel / coursework / humanities.
UPDATE question_sets
SET scene = CASE part_order
                WHEN 1 THEN '日常生活'
                WHEN 2 THEN '旅游'
                WHEN 3 THEN '作业讨论'
                WHEN 4 THEN '人文社科'
            END
WHERE paper_id = (SELECT id FROM exam_papers WHERE title = '自编模拟卷 1 · 完整一套')
  AND skill = 'LISTENING'
  AND part_order IN (1, 2, 3, 4);

-- Reading Passage 1..3 of the same paper: humanities / natural science / social studies.
UPDATE question_sets
SET scene = CASE part_order
                WHEN 1 THEN '人文社科'
                WHEN 2 THEN '自然科学'
                WHEN 3 THEN '社会研究'
            END
WHERE paper_id = (SELECT id FROM exam_papers WHERE title = '自编模拟卷 1 · 完整一套')
  AND skill = 'READING'
  AND part_order IN (1, 2, 3);
