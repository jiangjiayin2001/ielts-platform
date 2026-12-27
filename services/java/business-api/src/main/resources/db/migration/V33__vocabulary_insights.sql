-- V33__vocabulary_insights.sql
-- Purpose: 背单词增强（P1 语境挖空 / P2 错词本与薄弱词诊断 / P3 学习周报月报）。
--   1. vocab_reviews gains correct_streak and last_wrong_at:
--      * correct_streak counts consecutive correct answers since the last AGAIN; a word
--        leaves the mistake book once it reaches 2 (连续答对 2 次移出错词本).
--      * last_wrong_at remembers when the learner last got this word wrong (错词本排序/展示用).
--   2. vocab_answer_logs records every answered card (mode, rating, correct, elapsed_ms,
--      answered_at) so weekly / monthly reports can be aggregated by day in the learner's
--      timezone. Before V33 only the per-word aggregate row in vocab_reviews existed.
--
-- Backfill notes:
--   * Existing wrong words get last_wrong_at = last_review_at (best available approximation)
--     and keep correct_streak = 0, so every previously missed word starts inside the mistake book.
--   * Each existing vocab_reviews row is back-filled as ONE answer log at its last_review_at;
--     the outcome is inferred from FSRS state (RELEARNING means the last answer was AGAIN,
--     anything else is recorded as correct). This is an approximation for historical activity
--     only — every answer from V33 on is recorded exactly.
--
-- Rollback strategy (MySQL DDL is not transactional):
--   DROP TABLE vocab_answer_logs;
--   ALTER TABLE vocab_reviews DROP COLUMN last_wrong_at, DROP COLUMN correct_streak;
--   Dropping loses answer history; take a backup first on shared environments.
--
-- Append-only: V1-V32 are not modified.

ALTER TABLE vocab_reviews
    ADD COLUMN correct_streak INT NOT NULL DEFAULT 0
        COMMENT '自最近一次答错以来连续答对的次数，达到 2 次即从错词本移出' AFTER wrong_count,
    ADD COLUMN last_wrong_at DATETIME(3) NULL
        COMMENT '最近一次答错（rating=AGAIN）的时间' AFTER correct_streak;

UPDATE vocab_reviews
SET last_wrong_at = COALESCE(last_review_at, updated_at)
WHERE wrong_count > 0;

CREATE TABLE vocab_answer_logs (
    id          CHAR(36)    NOT NULL,
    user_id     CHAR(36)    NOT NULL,
    word_id     CHAR(36)    NOT NULL,
    mode        VARCHAR(20) NOT NULL COMMENT 'MEANING_CHOICE / LISTEN_CHOICE / SPELLING / FLASHCARD / CLOZE',
    rating      VARCHAR(10) NOT NULL COMMENT 'FSRS 评分：AGAIN / HARD / GOOD / EASY',
    correct     TINYINT(1)  NOT NULL COMMENT '1 = 答对（或单词卡自评记得），0 = 答错',
    elapsed_ms  INT         NULL COMMENT '这张卡从出现到提交的毫秒数',
    answered_at DATETIME(3) NOT NULL COMMENT '作答时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_vocab_answer_logs_user_time (user_id, answered_at),
    KEY idx_vocab_answer_logs_user_word (user_id, word_id, answered_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO vocab_answer_logs (id, user_id, word_id, mode, rating, correct, elapsed_ms, answered_at)
SELECT UUID(),
       r.user_id,
       r.word_id,
       'FLASHCARD',
       CASE WHEN r.state = 'RELEARNING' THEN 'AGAIN' ELSE 'GOOD' END,
       CASE WHEN r.state = 'RELEARNING' THEN 0 ELSE 1 END,
       NULL,
       COALESCE(r.last_review_at, r.updated_at)
FROM vocab_reviews r
WHERE COALESCE(r.last_review_at, r.updated_at) IS NOT NULL;