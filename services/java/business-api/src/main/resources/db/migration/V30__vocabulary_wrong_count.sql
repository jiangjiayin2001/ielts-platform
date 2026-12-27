-- V30__vocabulary_wrong_count.sql
-- Purpose: track how many times a learner actually got a word wrong (rating = AGAIN),
--   including the very first miss on a brand-new word. FSRS "lapses" intentionally only
--   counts forgetting a word that was already learned (a new word's first AGAIN keeps
--   lapses = 0), so the review queue weighting switches to this explicit column to match
--   what the learner sees as "答错过 N 次".
--
-- Notes:
--   * Existing rows are back-filled from lapses (best available approximation of history).
--   * New rows default to 0, so inserts that do not mention the column stay valid.
--   * Append-only: V1-V29 are not modified.
--
-- Rollback strategy (MySQL DDL is not transactional):
--   ALTER TABLE vocab_reviews DROP COLUMN wrong_count;

ALTER TABLE vocab_reviews
    ADD COLUMN wrong_count INT NOT NULL DEFAULT 0 COMMENT '答错次数（每次评 AGAIN 加一，含新词第一次）' AFTER lapses;

UPDATE vocab_reviews
SET wrong_count = lapses
WHERE lapses > 0;