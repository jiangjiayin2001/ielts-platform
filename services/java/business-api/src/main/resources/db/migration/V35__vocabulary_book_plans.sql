-- V35: one word book = one learning plan.
--
-- Before this migration, vocab_settings held a single row per learner and a nullable
-- book_id remembering which book they were studying; the daily new-word quota and target
-- retention were shared across all books.
--
-- After this migration:
--   * vocab_settings is keyed by (user_id, book_id): one row per added book.
--   * is_active marks the book the learner is currently studying (at most one per learner).
--   * new_per_day / target_retention belong to that specific book.

-- 1. Learners who never picked a book fall back to the default book (lowest sort_order).
UPDATE vocab_settings s
SET s.book_id = (SELECT b.id
                 FROM vocab_books b
                 ORDER BY b.sort_order ASC, b.name ASC
                 LIMIT 1)
WHERE s.book_id IS NULL;

-- 2. Add the active-book marker.
ALTER TABLE vocab_settings
    ADD COLUMN is_active TINYINT(1) NOT NULL DEFAULT 0 COMMENT '当前正在学习的词书（每用户至多一本）';

-- 3. Each existing row was a learner's single book, so it becomes their active book.
UPDATE vocab_settings
SET is_active = 1;

-- 4. Re-key by (user_id, book_id).
ALTER TABLE vocab_settings
    DROP PRIMARY KEY,
    ADD PRIMARY KEY (user_id, book_id);

-- 5. A settings row now always belongs to a concrete book.
ALTER TABLE vocab_settings
    MODIFY COLUMN book_id CHAR(36) NOT NULL COMMENT '该学习计划所属的词书';
