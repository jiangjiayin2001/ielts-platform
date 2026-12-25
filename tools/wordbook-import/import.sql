-- 开源词书导入（ECDICT, MIT）。来源文件由 tools/wordbook-import/extract.mjs 生成。
INSERT INTO vocab_books (id, slug, name, description, level, source, sort_order, built_in, created_at, updated_at)
VALUES
  (UUID(), 'ielts-ecdict', '雅思核心词库 · 学术版', '按雅思真题高频词整理，含音标、词性与中英释义', 'IELTS', 'ECDICT 开源词典（MIT）', 210, 0, NOW(3), NOW(3)),
  (UUID(), 'toefl-ecdict', '托福核心词库', '托福高频学术词汇，覆盖校园与讲座场景', 'TOEFL', 'ECDICT 开源词典（MIT）', 220, 0, NOW(3), NOW(3)),
  (UUID(), 'cet4-ecdict', '四级核心词库', '大学英语四级大纲高频词', 'CET-4', 'ECDICT 开源词典（MIT）', 230, 0, NOW(3), NOW(3)),
  (UUID(), 'cet6-ecdict', '六级核心词库', '大学英语六级大纲高频词', 'CET-6', 'ECDICT 开源词典（MIT）', 240, 0, NOW(3), NOW(3)),
  (UUID(), 'ky-ecdict', '考研核心词库', '考研英语大纲高频词', '考研', 'ECDICT 开源词典（MIT）', 250, 0, NOW(3), NOW(3)),
  (UUID(), 'gre-ecdict', 'GRE 核心词库', 'GRE 填空与阅读高频进阶词', 'GRE', 'ECDICT 开源词典（MIT）', 260, 0, NOW(3), NOW(3))
ON DUPLICATE KEY UPDATE
  name = VALUES(name), description = VALUES(description), level = VALUES(level),
  source = VALUES(source), sort_order = VALUES(sort_order), updated_at = NOW(3);

LOAD DATA INFILE '/var/lib/mysql-files/words.tsv'
IGNORE INTO TABLE vocab_words
CHARACTER SET utf8mb4
FIELDS TERMINATED BY '\t' LINES TERMINATED BY '\n'
(@word, @phonetic, @pos, @cn, @en, @cefr, @level)
SET id = UUID(),
    word = @word,
    phonetic = NULLIF(@phonetic, ''),
    part_of_speech = NULLIF(@pos, ''),
    meaning_cn = @cn,
    meaning_en = NULLIF(@en, ''),
    cefr = NULLIF(@cefr, ''),
    level = NULLIF(@level, ''),
    created_at = NOW(3),
    updated_at = NOW(3);

DROP TEMPORARY TABLE IF EXISTS tmp_book_words;
CREATE TEMPORARY TABLE tmp_book_words (
  slug VARCHAR(60) NOT NULL,
  word VARCHAR(80) NOT NULL,
  seq INT NOT NULL
) DEFAULT CHARSET = utf8mb4;

LOAD DATA INFILE '/var/lib/mysql-files/book_words.tsv'
INTO TABLE tmp_book_words
CHARACTER SET utf8mb4
FIELDS TERMINATED BY '\t' LINES TERMINATED BY '\n'
(slug, word, seq);

INSERT IGNORE INTO vocab_book_words (book_id, word_id, seq, created_at)
SELECT b.id, w.id, t.seq, NOW(3)
FROM tmp_book_words t
JOIN vocab_books b ON b.slug = t.slug
JOIN vocab_words w ON w.word = t.word;
