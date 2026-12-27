-- V27__vocabulary_fsrs.sql
-- Purpose: T57 vocabulary upgrade — FSRS spaced repetition, active recall, topic taxonomy.
--   1. vocab_words gains topic / CEFR / UK+US phonetics and audio / optional illustration /
--      collocation columns (all nullable so legacy rows stay valid).
--   2. vocab_reviews stores one FSRS memory state per (user_id, word_id).
--   3. vocab_settings stores each learner's daily new-word quota and target retention.
--
-- Design notes:
--   * No tenant column anywhere: ownership is user_id, always taken from the token.
--   * No foreign keys, matching the ops_events style; deletes are handled in application logic.
--   * UNIQUE(user_id, word_id) makes the study answer endpoint idempotent at storage level.
--   * KEY (user_id, due_at) serves the due queue ordered by due_at.
--   * Every timestamp column is DATETIME(3) storing UTC.
--
-- Rollback strategy (MySQL DDL is not transactional):
--   DROP TABLE vocab_settings; DROP TABLE vocab_reviews;
--   ALTER TABLE vocab_words DROP COLUMN collocation, DROP COLUMN illustration_url, ...
--   Dropping loses all learner review history; never run on a shared environment without a
--   backup.
--
-- Append-only: V1-V26 are not modified.

ALTER TABLE vocab_words
    ADD COLUMN topic VARCHAR(32) NULL COMMENT '话题分类，见 VocabularyTopic 枚举',
    ADD COLUMN cefr VARCHAR(4) NULL COMMENT 'CEFR 等级 A1..C2',
    ADD COLUMN phonetic_uk VARCHAR(80) NULL COMMENT '英式音标',
    ADD COLUMN phonetic_us VARCHAR(80) NULL COMMENT '美式音标',
    ADD COLUMN audio_uk_url VARCHAR(255) NULL COMMENT '英式发音音频地址',
    ADD COLUMN audio_us_url VARCHAR(255) NULL COMMENT '美式发音音频地址',
    ADD COLUMN illustration_url VARCHAR(255) NULL COMMENT '可选配图地址，走 /media',
    ADD COLUMN collocation VARCHAR(255) NULL COMMENT '常用搭配，如 make a decision';

CREATE TABLE vocab_reviews (
    id             CHAR(36)    NOT NULL,
    user_id        CHAR(36)    NOT NULL,
    word_id        CHAR(36)    NOT NULL,
    state          VARCHAR(12) NOT NULL,
    stability      DOUBLE      NOT NULL,
    difficulty     DOUBLE      NOT NULL,
    reps           INT         NOT NULL,
    lapses         INT         NOT NULL,
    last_review_at DATETIME(3) NULL,
    due_at         DATETIME(3) NOT NULL,
    created_at     DATETIME(3) NOT NULL,
    updated_at     DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_vocab_reviews_user_word (user_id, word_id),
    KEY idx_vocab_reviews_user_due (user_id, due_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE vocab_settings (
    user_id          CHAR(36) NOT NULL,
    new_per_day      INT      NOT NULL DEFAULT 15,
    target_retention DOUBLE   NOT NULL DEFAULT 0.9,
    created_at       DATETIME(3) NOT NULL,
    updated_at       DATETIME(3) NOT NULL,
    PRIMARY KEY (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Backfill legacy seeded rows so the library and topic statistics are meaningful immediately.
UPDATE vocab_words
SET cefr = level
WHERE cefr IS NULL
  AND level IS NOT NULL;

UPDATE vocab_words
SET topic = CASE
    WHEN tags LIKE '%education%' THEN 'EDUCATION'
    WHEN tags LIKE '%environment%' THEN 'ENVIRONMENT'
    WHEN tags LIKE '%health%' THEN 'HEALTH'
    WHEN tags LIKE '%technology%' THEN 'TECHNOLOGY'
    WHEN tags LIKE '%culture%' THEN 'CULTURE'
    WHEN tags LIKE '%economy%' THEN 'ECONOMY'
    WHEN tags LIKE '%travel%' THEN 'TRAVEL'
    WHEN tags LIKE '%employment%' THEN 'WORK'
    WHEN tags LIKE '%society%' THEN 'SOCIETY'
    WHEN tags LIKE '%transport%' THEN 'TRAVEL'
    ELSE NULL
END
WHERE topic IS NULL
  AND tags IS NOT NULL;
