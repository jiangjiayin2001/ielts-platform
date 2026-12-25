-- V32__ielts_only_word_books.sql
-- Purpose: Ashore is an IELTS-only product, so every word book must be an IELTS book.
--   1. Learners whose selected book disappears fall back to the default book (book_id = NULL).
--   2. Retire the non-IELTS books (TOEFL / CET-4 / CET-6 / 考研 / GRE). Their vocab_book_words
--      rows follow through ON DELETE CASCADE, the shared vocab_words rows stay untouched.
--   3. Delete words that no longer belong to any surviving book. Favourites, progress, review
--      cards and tag links of those words cascade with them; words kept in an IELTS book (and
--      the learners' data on them) are not affected.
--   4. Re-order the remaining IELTS books so the full academic core is the default choice and
--      add three CEFR band books (基础段 / 提升段 / 冲刺段) cut from that core, so learners can
--      pick a book by current level instead of facing 5000 words at once.
--   5. Every book is ordinary data afterwards: administrators can create, edit and delete books
--      and move words between books in the admin console — nothing below is referenced in code
--      except the seeded UUIDs themselves.
--
-- Rollback strategy: re-run the ECDICT import tool (tools/wordbook-import) to restore the
-- removed books and words from the CSV source; deleted favourites/progress cannot be restored
-- and must come from the pre-migration backup.
--
-- Append-only: V1-V31 are not modified.

-- 1. Selections pointing at a book that is about to be removed fall back to the default book.
UPDATE vocab_settings
SET book_id = NULL,
    updated_at = '2026-01-01 00:00:00.000'
WHERE book_id IS NOT NULL
  AND book_id NOT IN ('c1000000-0000-4000-8000-000000000001',
                      '5cb3ff6b-006d-11f2-98c8-0e39aace98a0');

-- 2. Only IELTS books survive.
DELETE FROM vocab_books
WHERE slug NOT IN ('ielts-builtin', 'ielts-ecdict');

-- 3. Words that are not in any surviving book have no place in an IELTS-only catalogue.
DELETE w
FROM vocab_words w
WHERE NOT EXISTS (
    SELECT 1 FROM vocab_book_words bw WHERE bw.word_id = w.id
);

-- 4a. Re-order the surviving IELTS books: academic core (default) → band books → starter pack.
UPDATE vocab_books
SET description = '按雅思真题高频词整理，含音标、词性与中英释义；适合目标 6.5–7.5、想一次覆盖全部核心词的考生。',
    source = 'ECDICT 开源词典（MIT）',
    sort_order = 100,
    built_in = 1,
    updated_at = '2026-01-01 00:00:00.000'
WHERE slug = 'ielts-ecdict';

UPDATE vocab_books
SET sort_order = 200,
    built_in = 1,
    updated_at = '2026-01-01 00:00:00.000'
WHERE slug = 'ielts-builtin';

-- 4b. CEFR band books cut from the academic core (a word may sit in several books).
INSERT INTO vocab_books
    (id, slug, name, description, level, source, sort_order, built_in, created_at, updated_at)
VALUES
    ('d1000000-0000-4000-8000-000000000001', 'ielts-band-foundation',
     '雅思核心词 · 基础段（A1–A2）',
     '从雅思核心词库按 CEFR 难度筛出的入门词，适合基础较弱、想先把日常与校园场景词打牢的考生。',
     'A1-A2', 'ECDICT 开源词典（MIT）', 110, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('d1000000-0000-4000-8000-000000000002', 'ielts-band-intermediate',
     '雅思核心词 · 提升段（B1–B2）',
     '目标 6.5 分的主力词汇：阅读与听力里反复出现的学术与场景词。',
     'B1-B2', 'ECDICT 开源词典（MIT）', 120, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('d1000000-0000-4000-8000-000000000003', 'ielts-band-advanced',
     '雅思核心词 · 冲刺段（C1–C2）',
     '目标 7 分以上的高分词汇：写作与口语里拉开差距的进阶表达。',
     'C1-C2', 'ECDICT 开源词典（MIT）', 130, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000');

INSERT INTO vocab_book_words (book_id, word_id, seq, created_at)
SELECT 'd1000000-0000-4000-8000-000000000001' AS book_id,
       bw.word_id AS word_id,
       ROW_NUMBER() OVER (ORDER BY bw.seq ASC, bw.word_id ASC) AS seq,
       '2026-01-01 00:00:00.000' AS created_at
FROM vocab_book_words bw
INNER JOIN vocab_words w ON w.id = bw.word_id
WHERE bw.book_id = '5cb3ff6b-006d-11f2-98c8-0e39aace98a0'
  AND w.cefr IN ('A1', 'A2')
ON DUPLICATE KEY UPDATE seq = vocab_book_words.seq;

INSERT INTO vocab_book_words (book_id, word_id, seq, created_at)
SELECT 'd1000000-0000-4000-8000-000000000002' AS book_id,
       bw.word_id AS word_id,
       ROW_NUMBER() OVER (ORDER BY bw.seq ASC, bw.word_id ASC) AS seq,
       '2026-01-01 00:00:00.000' AS created_at
FROM vocab_book_words bw
INNER JOIN vocab_words w ON w.id = bw.word_id
WHERE bw.book_id = '5cb3ff6b-006d-11f2-98c8-0e39aace98a0'
  AND w.cefr IN ('B1', 'B2')
ON DUPLICATE KEY UPDATE seq = vocab_book_words.seq;

INSERT INTO vocab_book_words (book_id, word_id, seq, created_at)
SELECT 'd1000000-0000-4000-8000-000000000003' AS book_id,
       bw.word_id AS word_id,
       ROW_NUMBER() OVER (ORDER BY bw.seq ASC, bw.word_id ASC) AS seq,
       '2026-01-01 00:00:00.000' AS created_at
FROM vocab_book_words bw
INNER JOIN vocab_words w ON w.id = bw.word_id
WHERE bw.book_id = '5cb3ff6b-006d-11f2-98c8-0e39aace98a0'
  AND w.cefr IN ('C1', 'C2')
ON DUPLICATE KEY UPDATE seq = vocab_book_words.seq;