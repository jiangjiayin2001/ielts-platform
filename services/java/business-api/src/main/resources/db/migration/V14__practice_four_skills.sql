-- V14__practice_four_skills.sql
-- Purpose: extend the practice slice (V12/V13 untouched) so LISTENING / READING / WRITING /
--   SPEAKING question sets can be authored and practised:
--   1. questions.type CHECK accepts two new non-graded types:
--        ESSAY           - writing task, answer_json is an empty object {} (no auto grading)
--        SPEAKING_PROMPT - speaking cue card, answer_json is an empty object {} (no auto grading)
--   2. practice_answers.is_correct becomes NULLABLE: graded rows store 0/1, non-graded rows
--      (ESSAY / SPEAKING_PROMPT) store NULL so they are never counted as wrong.
--   3. question_sets.audio_url stores an optional, relative URL of a self-made audio file
--      (e.g. /audio/listening-library-enquiry.wav). Only the address is stored here: no binary
--      audio, no upload endpoint, no object storage is introduced in this batch.
--
-- Rollback strategy (MySQL DDL is not transactional):
--   ESSAY / SPEAKING_PROMPT rows must be deleted or migrated before the old CHECK can be
--   restored; non-null is_correct must be restored before the column can be made NOT NULL;
--   then DROP COLUMN audio_url. Never run a rollback on a shared environment without a backup.
--
-- Append-only: V12 and V13 are not modified.

-- 1. Widen the question type vocabulary (MySQL 8: DROP CHECK removes the named constraint).
ALTER TABLE questions DROP CHECK ck_questions_type;

ALTER TABLE questions
    ADD CONSTRAINT ck_questions_type
        CHECK (type IN ('SINGLE_CHOICE', 'TRUE_FALSE_NOT_GIVEN', 'SHORT_ANSWER', 'ESSAY', 'SPEAKING_PROMPT'));

-- 2. Non-graded answers carry is_correct = NULL. The existing CHECK (is_correct IN (0, 1))
--    already accepts NULL (UNKNOWN), so only nullability changes.
ALTER TABLE practice_answers MODIFY COLUMN is_correct TINYINT(1) NULL;

-- 3. Optional relative audio address for listening sets; no binary content is stored.
ALTER TABLE question_sets ADD COLUMN audio_url VARCHAR(512) NULL AFTER level;
