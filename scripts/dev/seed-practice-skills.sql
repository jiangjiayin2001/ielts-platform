-- seed-practice-skills.sql
-- Purpose: development/demo seed for the four-skill practice slice (T28): LISTENING / READING / WRITING / SPEAKING.
-- NOT a Flyway migration: schema is owned by V12-V14, this file is environment data only.
-- Idempotent: fixed UUIDs + INSERT ... ON DUPLICATE KEY UPDATE, so re-running is safe.
--
-- 内容说明（重要）：
--   * 所有题目、音频文字稿、范文提示均为**自制样题**，不是剑桥雅思真题，避免版权问题。
--   * 听力音频是仓库内自制文件 apps/web/public/audio/listening-library-enquiry.wav，
--     audio_url 存相对地址 /audio/....wav（不存二进制）。
--   * ESSAY / SPEAKING_PROMPT 不自动判分，answer_json 用空对象 {}（列是 NOT NULL，但没有标准答案）。
--
-- Usage (compose environment):
--   docker compose exec -T mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" ielts_platform' < scripts/dev/seed-practice-skills.sql

SET NAMES utf8mb4;

INSERT INTO question_sets (id, title, skill, level, audio_url, content_version, license_status, created_at)
VALUES
  ('a1000000-0000-4000-8000-000000000001', '自制样题 · 听力 Section 1 图书馆咨询', 'LISTENING', 'B1',
   '/audio/listening-library-enquiry.wav', 1, 'INTERNAL', '2026-12-25 02:00:00.000'),
  ('a1000000-0000-4000-8000-000000000002', '自制样题 · 阅读 城市自行车道', 'READING', 'B1',
   NULL, 1, 'INTERNAL', '2026-12-25 02:05:00.000'),
  ('a1000000-0000-4000-8000-000000000003', '自制样题 · 写作 Task 2 公共图书馆', 'WRITING', 'B2',
   NULL, 1, 'INTERNAL', '2026-12-25 02:10:00.000'),
  ('a1000000-0000-4000-8000-000000000004', '自制样题 · 口语 Part 2 一次短途旅行', 'SPEAKING', 'B1',
   NULL, 1, 'INTERNAL', '2026-12-25 02:15:00.000')
ON DUPLICATE KEY UPDATE title = VALUES(title), skill = VALUES(skill), level = VALUES(level),
                        audio_url = VALUES(audio_url);

INSERT INTO questions (id, question_set_id, seq, type, content_json, answer_json, explanation_json, created_at)
VALUES
  -- 听力：SINGLE_CHOICE x2 + TRUE_FALSE_NOT_GIVEN
  ('c1000000-0000-4000-8000-000000000001', 'a1000000-0000-4000-8000-000000000001', 1, 'SINGLE_CHOICE',
   '{"prompt": "On Saturdays, the library closes at ...", "options": ["four in the afternoon", "six in the evening", "nine in the morning", "ten at night"]}',
   '{"value": "A"}',
   '{"text": "The librarian says: open until four on Saturdays."}',
   '2026-12-25 02:00:01.000'),
  ('c1000000-0000-4000-8000-000000000002', 'a1000000-0000-4000-8000-000000000001', 2, 'TRUE_FALSE_NOT_GIVEN',
   '{"prompt": "Local residents have to pay to join the library.", "options": ["TRUE", "FALSE", "NOT GIVEN"]}',
   '{"value": "FALSE"}',
   '{"text": "Membership is free for local residents."}',
   '2026-12-25 02:00:02.000'),
  ('c1000000-0000-4000-8000-000000000003', 'a1000000-0000-4000-8000-000000000001', 3, 'SINGLE_CHOICE',
   '{"prompt": "How much does printing cost per page?", "options": ["ten pence", "twenty pence", "one pound", "free of charge"]}',
   '{"value": "A"}',
   '{"text": "Printing costs ten pence per page."}',
   '2026-12-25 02:00:03.000'),

  -- 阅读：题干里自带短文（自制），换行用 \n\n，前端需按 pre-line 渲染
  ('c1000000-0000-4000-8000-000000000004', 'a1000000-0000-4000-8000-000000000002', 1, 'TRUE_FALSE_NOT_GIVEN',
   JSON_OBJECT('prompt', CONCAT('Read the passage, then decide whether the statement is true, false or not given.', CHAR(10 USING utf8mb4), CHAR(10 USING utf8mb4), 'In 2019 the city of Northbridge replaced two car lanes on its busiest bridge with a protected bicycle lane. Within two years, the number of people cycling across the bridge at peak hours tripled, while average car journey times rose by less than four minutes. Shop owners who had opposed the change reported that takings were unchanged, and several said that deliveries by cargo bike had become cheaper than by van.', CHAR(10 USING utf8mb4), CHAR(10 USING utf8mb4), 'Statement: Cycling across the bridge more than doubled within two years of the change.'), 'options', JSON_ARRAY('TRUE', 'FALSE', 'NOT GIVEN')),
   '{"value": "TRUE"}',
   '{"text": "The passage says the number of people cycling tripled, which is more than double."}',
   '2026-12-25 02:05:01.000'),
  ('c1000000-0000-4000-8000-000000000005', 'a1000000-0000-4000-8000-000000000002', 2, 'SINGLE_CHOICE',
   '{"prompt": "According to the passage, what happened to average car journey times?", "options": ["they rose by under four minutes", "they doubled", "they fell slightly", "the passage does not say"]}',
   '{"value": "A"}',
   '{"text": "Rising by less than four minutes matches option A."}',
   '2026-12-25 02:05:02.000'),
  ('c1000000-0000-4000-8000-000000000006', 'a1000000-0000-4000-8000-000000000002', 3, 'SHORT_ANSWER',
   '{"prompt": "Which kind of bike made deliveries cheaper for some shops? Answer in one or two words."}',
   '{"value": "cargo bike"}',
   '{"text": "Deliveries by cargo bike had become cheaper than by van."}',
   '2026-12-25 02:05:03.000'),

  -- 写作：ESSAY，不自动判分
  ('c1000000-0000-4000-8000-000000000007', 'a1000000-0000-4000-8000-000000000003', 1, 'ESSAY',
   '{"prompt": "Some people believe public libraries are no longer necessary because most information is available online. To what extent do you agree or disagree? Give reasons for your answer and include any relevant examples from your own knowledge or experience. Write at least 250 words.", "minWords": 250}',
   '{}',
   '{"text": "这是一道自制写作题，本期不自动评分，交卷后标记为待评分。"}',
   '2026-12-25 02:10:01.000'),

  -- 口语：SPEAKING_PROMPT（Part 2 cue card），不自动判分
  ('c1000000-0000-4000-8000-000000000008', 'a1000000-0000-4000-8000-000000000004', 1, 'SPEAKING_PROMPT',
   '{"prompt": "Describe a short trip you enjoyed. You should say:", "part": "PART2", "bulletPoints": ["where you went", "who you went with", "what you did there", "and explain why you enjoyed it"]}',
   '{}',
   '{"text": "这是一道自制口语题，本期不录音也不自动评分，交卷后标记为待评分。"}',
   '2026-12-25 02:15:01.000')
ON DUPLICATE KEY UPDATE content_json = VALUES(content_json), answer_json = VALUES(answer_json),
                        explanation_json = VALUES(explanation_json), type = VALUES(type);
