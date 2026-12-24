-- V15__exam_papers.sql
-- Purpose: extend the practice slice from single question sets to full exam papers
--   (paper -> part/passage/task -> questions) without breaking legacy standalone sets
--   (question_sets.paper_id IS NULL):
--   1. exam_papers stores one mock paper (Academic / General Training) with its licensing state
--      and an optional administrator-filled source_label (provenance, e.g. a self-made mock or
--      a book/test reference; free text, never an enum).
--   2. question_sets is reused as a Part/Passage/Task: paper_id, part_order, part_label,
--      instructions, passage_text and duration_seconds are filled only when the row belongs to a
--      paper; the unique key (paper_id, skill, part_order) stops two parts from sharing an order
--      within the same paper + skill. Rows with paper_id NULL keep the legacy meaning.
--   3. questions.number holds the global question number (1..40) inside a paper; it is NULL for
--      legacy sets which keep using only seq.
--   4. practice_sessions supports a whole-paper attempt: question_set_id becomes NULL and
--      paper_id + skill + time_limit_seconds are added; the paper FK deliberately has no cascade so
--      answered papers can never be silently deleted by the database.
--   5. questions.type vocabulary widens to the nine IELTS question types; ESSAY and
--      SPEAKING_PROMPT stay non-auto-graded (practice_answers.is_correct is already nullable from
--      V14).
--
-- Rollback strategy (MySQL DDL is not transactional):
--   Delete paper sessions first, drop the paper FK/columns from practice_sessions, drop questions
--   number key/check/column, drop the part columns/keys/FK from question_sets, restore the old
--   questions.type CHECK, drop exam_papers. Dropping loses all paper attempts; never run on a
--   shared environment without an approved backup.
--
-- Append-only: V1-V14 are not modified.

CREATE TABLE exam_papers (
    id             CHAR(36)     NOT NULL,
    title          VARCHAR(200) NOT NULL,
    module         VARCHAR(20)  NOT NULL,
    license_status VARCHAR(16)  NOT NULL,
    description    VARCHAR(500) NULL,
    source_label   VARCHAR(120) NULL,
    created_at     DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_exam_papers_module_created (module, created_at),
    CONSTRAINT ck_exam_papers_module CHECK (module IN ('ACADEMIC', 'GENERAL_TRAINING')),
    CONSTRAINT ck_exam_papers_license CHECK (license_status IN ('LICENSED', 'INTERNAL', 'UNRATED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

ALTER TABLE question_sets
    ADD COLUMN paper_id          CHAR(36)     NULL AFTER id,
    ADD COLUMN part_order        INT          NULL AFTER paper_id,
    ADD COLUMN part_label        VARCHAR(32)  NULL AFTER part_order,
    ADD COLUMN instructions      VARCHAR(1000) NULL AFTER part_label,
    ADD COLUMN passage_text      MEDIUMTEXT   NULL AFTER instructions,
    ADD COLUMN duration_seconds  INT          NULL AFTER passage_text,
    ADD CONSTRAINT fk_question_sets_paper FOREIGN KEY (paper_id) REFERENCES exam_papers (id) ON DELETE CASCADE,
    ADD CONSTRAINT ck_question_sets_part_order CHECK (part_order IS NULL OR part_order >= 1),
    ADD UNIQUE KEY uk_question_sets_paper_skill_part (paper_id, skill, part_order);

ALTER TABLE questions
    ADD COLUMN number INT NULL AFTER seq,
    ADD UNIQUE KEY uk_questions_set_number (question_set_id, number),
    ADD CONSTRAINT ck_questions_number CHECK (number IS NULL OR number >= 1);

ALTER TABLE practice_sessions
    MODIFY COLUMN question_set_id CHAR(36) NULL,
    ADD COLUMN paper_id          CHAR(36) NULL AFTER user_id,
    ADD COLUMN skill             VARCHAR(16) NULL AFTER paper_id,
    ADD COLUMN time_limit_seconds INT NULL AFTER total_questions,
    ADD CONSTRAINT fk_practice_sessions_paper FOREIGN KEY (paper_id) REFERENCES exam_papers (id);

ALTER TABLE questions DROP CHECK ck_questions_type;
ALTER TABLE questions ADD CONSTRAINT ck_questions_type CHECK (type IN (
    'SINGLE_CHOICE', 'MULTIPLE_ANSWER', 'TRUE_FALSE_NOT_GIVEN', 'YES_NO_NOT_GIVEN',
    'MATCHING', 'COMPLETION', 'SHORT_ANSWER', 'ESSAY', 'SPEAKING_PROMPT'));
