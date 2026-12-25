-- V22__vocabulary_favorites.sql
-- Purpose: add the learner vocabulary favorites slice (T40):
--   1. vocab_favorites stores one favorite row per (user_id, word_id) with an optional
--      learner note and creation timestamp.
--   2. It is intentionally separate from vocab_progress so favorites never change the
--      spaced-repetition state (semantics stay independent).
--   3. UNIQUE(user_id, word_id) makes the favorite endpoint idempotent at storage level;
--      KEY(user_id, created_at) serves the newest-first favorites list.
--   4. FKs cascade from users and vocab_words so deleting either side never leaves orphans.
--
-- Rollback strategy (MySQL DDL is not transactional):
--   DROP TABLE vocab_favorites;
--   Dropping loses every learner favorite and note; never run on a shared environment without
--   an approved backup.
--
-- Append-only: V1-V21 are not modified.

CREATE TABLE vocab_favorites (
    id         CHAR(36)     NOT NULL,
    user_id    CHAR(36)     NOT NULL,
    word_id    CHAR(36)     NOT NULL,
    note       VARCHAR(200) NULL,
    created_at DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_vocab_favorites (user_id, word_id),
    KEY idx_vocab_favorites_user (user_id, created_at),
    CONSTRAINT fk_vocab_favorites_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_vocab_favorites_word
        FOREIGN KEY (word_id) REFERENCES vocab_words (id) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
