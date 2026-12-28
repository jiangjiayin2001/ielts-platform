-- V12__practice_core.sql
-- Purpose: Create the core practice tables for M1-2 (student practice slice):
--   1. question_sets  - exercise groups published to learners (skill + level + version).
--   2. questions      - ordered questions inside a set, content stored as JSON.
--   3. practice_sessions - one learner attempt of one set; status is the concurrency guard.
--   4. practice_answers  - one immutable answer row per question per session.
--
-- Depends on:
--   - V10__identity_and_roles.sql / V11__admin_student_management.sql (frozen; V1-V11 untouched)
--   - D12 (two-role model STUDENT / ADMIN)
--   - D13 (migrations are append-only)
--   - docs/04-DATABASE-DESIGN.md section 3 (planned entities now materialized)
--   - docs/adr/0004 (optimistic concurrency: status is a guarded column, no version column)
--
-- Design notes:
--   * No tenant column anywhere (docs/04 section 1): ownership is user_id, taken from the
--     authenticated context only.
--   * skill / type / license / status vocabularies are enforced by CHECK constraints so the
--     database stays the source of truth; Java enums mirror these exact values.
--   * Every timestamp column is DATETIME(3) storing UTC.
--   * total_questions is denormalized onto practice_sessions so a submitted session stays
--     auditable even if a question set is later revised; correct_count is NULL until submit.
--   * practice_answers has UNIQUE(session_id, question_id): one answer per question per attempt,
--     and the second submit of the same session cannot create duplicates.
--
-- Rollback strategy (MySQL DDL is not transactional, so rollback is an explicit downward step):
--   DROP TABLE practice_answers; DROP TABLE practice_sessions; DROP TABLE questions;
--   DROP TABLE question_sets;
--   Dropping loses all learner practice history; never run on a shared environment without an
--   approved data migration plan.
--
-- No DROP TABLE of existing tables, no ALTER of existing tables, no seed/business data here.

CREATE TABLE question_sets (
    id              CHAR(36)     NOT NULL,
    title           VARCHAR(200) NOT NULL,
    skill           VARCHAR(16)  NOT NULL,
    level           VARCHAR(16)  NOT NULL,
    content_version INT          NOT NULL DEFAULT 1,
    license_status  VARCHAR(16)  NOT NULL,
    created_at      DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_question_sets_skill_created (skill, created_at),
    CONSTRAINT ck_question_sets_skill
        CHECK (skill IN ('LISTENING', 'READING', 'WRITING', 'SPEAKING')),
    CONSTRAINT ck_question_sets_license
        CHECK (license_status IN ('LICENSED', 'INTERNAL', 'UNRATED')),
    CONSTRAINT ck_question_sets_content_version
        CHECK (content_version >= 1)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE questions (
    id              CHAR(36)      NOT NULL,
    question_set_id CHAR(36)      NOT NULL,
    seq             INT           NOT NULL,
    type            VARCHAR(24)   NOT NULL,
    content_json    JSON          NOT NULL,
    answer_json     JSON          NOT NULL,
    explanation_json JSON         NULL,
    created_at      DATETIME(3)   NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_questions_set_seq (question_set_id, seq),
    CONSTRAINT fk_questions_question_set
        FOREIGN KEY (question_set_id) REFERENCES question_sets (id) ON DELETE CASCADE,
    CONSTRAINT ck_questions_type
        CHECK (type IN ('SINGLE_CHOICE', 'TRUE_FALSE_NOT_GIVEN', 'SHORT_ANSWER')),
    CONSTRAINT ck_questions_seq CHECK (seq >= 1)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE practice_sessions (
    id              CHAR(36)    NOT NULL,
    user_id         CHAR(36)    NOT NULL,
    question_set_id CHAR(36)    NOT NULL,
    status          VARCHAR(16) NOT NULL,
    total_questions INT         NOT NULL,
    correct_count   INT         NULL,
    elapsed_seconds INT         NULL,
    started_at      DATETIME(3) NOT NULL,
    submitted_at    DATETIME(3) NULL,
    PRIMARY KEY (id),
    KEY idx_practice_sessions_user_started (user_id, started_at),
    KEY idx_practice_sessions_question_set (question_set_id),
    CONSTRAINT fk_practice_sessions_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_practice_sessions_question_set
        FOREIGN KEY (question_set_id) REFERENCES question_sets (id),
    CONSTRAINT ck_practice_sessions_status
        CHECK (status IN ('IN_PROGRESS', 'SUBMITTED')),
    CONSTRAINT ck_practice_sessions_total_questions CHECK (total_questions >= 0),
    CONSTRAINT ck_practice_sessions_correct_count
        CHECK (correct_count IS NULL OR correct_count >= 0),
    CONSTRAINT ck_practice_sessions_elapsed_seconds
        CHECK (elapsed_seconds IS NULL OR elapsed_seconds >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE practice_answers (
    id          CHAR(36)    NOT NULL,
    session_id  CHAR(36)    NOT NULL,
    question_id CHAR(36)    NOT NULL,
    answer_json JSON        NOT NULL,
    is_correct  TINYINT(1)  NOT NULL,
    created_at  DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_practice_answers_session_question (session_id, question_id),
    CONSTRAINT fk_practice_answers_session
        FOREIGN KEY (session_id) REFERENCES practice_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_practice_answers_question
        FOREIGN KEY (question_id) REFERENCES questions (id),
    CONSTRAINT ck_practice_answers_is_correct CHECK (is_correct IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
