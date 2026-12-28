-- V21__writing_reviews.sql
-- Purpose: add asynchronous writing review (T39): a learner submits an essay, a deterministic
--   rule-based worker turns it into a structured report, and revisions chain into versions.
--   1. writing_reviews stores one review task per submitted essay version: the original prompt and
--      essay text, a SHA-256 essay hash for idempotency, the task type (TASK1 / TASK2), the worker
--      status plus retry bookkeeping, the optional JSON report and the version-chain root.
--   2. UNIQUE(user_id, essay_hash, version) stops the same essay version from being queued twice.
--   3. KEY(status, next_attempt_at) serves the worker's pending-task poll; KEY(user_id, created_at)
--      serves the learner's newest-first list.
--   4. FKs only on user_id: deleting a user removes their reviews; session_id / question_id are
--      soft references so a practice session or question can be removed without blocking history.
--
-- Rollback strategy (MySQL DDL is not transactional):
--   DROP TABLE writing_reviews;
--   Dropping loses every submitted essay and report; never run on a shared environment without an
--   approved backup.
--
-- Append-only: V1-V20 are not modified.

CREATE TABLE writing_reviews (
    id               CHAR(36)       NOT NULL,
    user_id          CHAR(36)       NOT NULL,
    session_id       CHAR(36)       NULL,
    question_id      CHAR(36)       NULL,
    task_type        VARCHAR(8)     NOT NULL,
    prompt_text      TEXT           NOT NULL,
    essay_text       MEDIUMTEXT     NOT NULL,
    essay_hash       CHAR(64)       NOT NULL,
    word_count       INT            NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    attempt_count    INT            NOT NULL DEFAULT 0,
    next_attempt_at  DATETIME(3)    NULL,
    root_id          CHAR(36)       NULL,
    version          INT            NOT NULL DEFAULT 1,
    report_json      JSON           NULL,
    error_message    VARCHAR(255)   NULL,
    model_id         VARCHAR(64)    NULL,
    rubric_version   VARCHAR(32)    NULL,
    created_at       DATETIME(3)    NOT NULL,
    updated_at       DATETIME(3)    NOT NULL,
    completed_at     DATETIME(3)    NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_writing_reviews_user_hash_version (user_id, essay_hash, version),
    KEY idx_writing_reviews_pending (status, next_attempt_at),
    KEY idx_writing_reviews_user_created (user_id, created_at),
    CONSTRAINT fk_writing_reviews_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_writing_reviews_task_type
        CHECK (task_type IN ('TASK1', 'TASK2')),
    CONSTRAINT ck_writing_reviews_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED')),
    CONSTRAINT ck_writing_reviews_version
        CHECK (version >= 1),
    CONSTRAINT ck_writing_reviews_attempt_count
        CHECK (attempt_count >= 0),
    CONSTRAINT ck_writing_reviews_word_count
        CHECK (word_count >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
