-- V31__vocabulary_tags_and_books.sql
-- Purpose: make word tags data-driven and introduce word books (词书).
--   1. vocab_tags holds the tag dictionary. Tags are rows, not an enum: administrators can add,
--      rename and delete them, and every word book shares the same tag dictionary.
--   2. vocab_word_tags is the N:N link between a word and its tags.
--   3. vocab_books / vocab_book_words describe a word book and its ordered word list, so one
--      physical word row can belong to several books (IELTS / CET4 / CET6 ...) without copies.
--   4. vocab_settings.book_id remembers which book a learner is currently studying.
--
-- Design notes:
--   * vocab_words.topic stays for backward compatibility (distractor picking) but is no longer
--     the source of truth for what the learner sees; display labels come from vocab_tags.
--   * No tenant column anywhere: books are global content, selection is per user.
--   * Every timestamp column is DATETIME(3) storing UTC.
--
-- Rollback strategy (MySQL DDL is not transactional):
--   ALTER TABLE vocab_settings DROP COLUMN book_id;
--   DROP TABLE vocab_book_words; DROP TABLE vocab_books;
--   DROP TABLE vocab_word_tags; DROP TABLE vocab_tags;
--   Dropping loses the tag dictionary and book membership; never run on a shared environment
--   without an approved backup.
--
-- Append-only: V1-V30 are not modified.

CREATE TABLE vocab_tags (
    id         CHAR(36)    NOT NULL,
    name       VARCHAR(40) NOT NULL,
    sort_order INT         NOT NULL DEFAULT 0,
    built_in   TINYINT(1)  NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_vocab_tags_name (name),
    KEY idx_vocab_tags_sort (sort_order, name)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE vocab_word_tags (
    word_id    CHAR(36)    NOT NULL,
    tag_id     CHAR(36)    NOT NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (word_id, tag_id),
    KEY idx_vocab_word_tags_tag (tag_id),
    CONSTRAINT fk_vocab_word_tags_word
        FOREIGN KEY (word_id) REFERENCES vocab_words (id) ON DELETE CASCADE,
    CONSTRAINT fk_vocab_word_tags_tag
        FOREIGN KEY (tag_id) REFERENCES vocab_tags (id) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE vocab_books (
    id          CHAR(36)     NOT NULL,
    slug        VARCHAR(60)  NOT NULL,
    name        VARCHAR(80)  NOT NULL,
    description VARCHAR(300) NULL,
    level       VARCHAR(24)  NULL,
    source      VARCHAR(200) NULL,
    sort_order  INT          NOT NULL DEFAULT 0,
    built_in    TINYINT(1)   NOT NULL DEFAULT 0,
    created_at  DATETIME(3)  NOT NULL,
    updated_at  DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_vocab_books_slug (slug),
    KEY idx_vocab_books_sort (sort_order, name)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE vocab_book_words (
    book_id    CHAR(36)    NOT NULL,
    word_id    CHAR(36)    NOT NULL,
    seq        INT         NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (book_id, word_id),
    KEY idx_vocab_book_words_word (word_id),
    KEY idx_vocab_book_words_seq (book_id, seq),
    CONSTRAINT fk_vocab_book_words_book
        FOREIGN KEY (book_id) REFERENCES vocab_books (id) ON DELETE CASCADE,
    CONSTRAINT fk_vocab_book_words_word
        FOREIGN KEY (word_id) REFERENCES vocab_words (id) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

ALTER TABLE vocab_settings
    ADD COLUMN book_id CHAR(36) NULL COMMENT '当前学习词书，NULL 表示使用默认词书';

-- Seed the initial tag dictionary (same labels the old enum exposed, now editable rows).
INSERT INTO vocab_tags (id, name, sort_order, built_in, created_at, updated_at)
VALUES
    ('b1000000-0000-4000-8000-000000000001', '教育', 10, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('b1000000-0000-4000-8000-000000000002', '环境', 20, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('b1000000-0000-4000-8000-000000000003', '健康', 30, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('b1000000-0000-4000-8000-000000000004', '科技', 40, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('b1000000-0000-4000-8000-000000000005', '社会', 50, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('b1000000-0000-4000-8000-000000000006', '工作', 60, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('b1000000-0000-4000-8000-000000000007', '旅游', 70, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('b1000000-0000-4000-8000-000000000008', '媒体', 80, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('b1000000-0000-4000-8000-000000000009', '文化', 90, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('b1000000-0000-4000-8000-00000000000a', '政府', 100, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('b1000000-0000-4000-8000-00000000000b', '经济', 110, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000'),
    ('b1000000-0000-4000-8000-00000000000c', '生活', 120, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000');

-- Backfill: every legacy topic code becomes a tag link on the word.
INSERT INTO vocab_word_tags (word_id, tag_id, created_at)
SELECT w.id AS word_id, t.id AS tag_id, '2026-01-01 00:00:00.000' AS created_at
FROM vocab_words w
INNER JOIN vocab_tags t
        ON t.name = CASE w.topic
            WHEN 'EDUCATION' THEN '教育'
            WHEN 'ENVIRONMENT' THEN '环境'
            WHEN 'HEALTH' THEN '健康'
            WHEN 'TECHNOLOGY' THEN '科技'
            WHEN 'SOCIETY' THEN '社会'
            WHEN 'WORK' THEN '工作'
            WHEN 'TRAVEL' THEN '旅游'
            WHEN 'MEDIA' THEN '媒体'
            WHEN 'CULTURE' THEN '文化'
            WHEN 'GOVERNMENT' THEN '政府'
            WHEN 'ECONOMY' THEN '经济'
            WHEN 'DAILY_LIFE' THEN '生活'
            ELSE NULL
        END
WHERE w.topic IS NOT NULL
ON DUPLICATE KEY UPDATE word_id = vocab_word_tags.word_id;

-- Built-in book: the hand-written demo words. Imported books are appended by the import tool
-- (tools/wordbook-import) with sort_order < 100 so they become the default choice.
INSERT INTO vocab_books
    (id, slug, name, description, level, source, sort_order, built_in, created_at, updated_at)
VALUES
    ('c1000000-0000-4000-8000-000000000001', 'ielts-builtin', '雅思核心词 · 精讲 60 词',
     '内置的 60 个雅思高频词，带例句、搭配与中文翻译，适合先熟悉题型。',
     'A2-B2', 'Ashore 自建', 100, 1, '2026-01-01 00:00:00.000', '2026-01-01 00:00:00.000');

INSERT INTO vocab_book_words (book_id, word_id, seq, created_at)
SELECT
    'c1000000-0000-4000-8000-000000000001' AS book_id,
    w.id AS word_id,
    ROW_NUMBER() OVER (ORDER BY w.created_at ASC, w.word ASC) AS seq,
    '2026-01-01 00:00:00.000' AS created_at
FROM vocab_words w
ON DUPLICATE KEY UPDATE seq = vocab_book_words.seq;
