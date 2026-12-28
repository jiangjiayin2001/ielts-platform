-- seed-practice.sql
-- Purpose: development/demo seed for the practice slice (M1-2).
-- NOT a Flyway migration: seeds are environment data, schema is owned by V1-V12.
-- Idempotent: fixed UUIDs + INSERT ... ON DUPLICATE KEY UPDATE, so re-running is safe.
--
-- Usage (compose environment):
--   docker compose exec -T mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" ielts_platform' < scripts/dev/seed-practice.sql

SET NAMES utf8mb4;

INSERT INTO question_sets (id, title, skill, level, content_version, license_status, created_at)
VALUES ('a0000000-0000-4000-8000-000000000001', '雅思阅读 · 判断题入门', 'READING', 'B1', 1, 'INTERNAL',
        '2026-12-24 08:00:00.000'),
       ('a0000000-0000-4000-8000-000000000002', '雅思阅读 · 单选题热身', 'READING', 'B1', 1, 'INTERNAL',
        '2026-12-24 08:05:00.000')
ON DUPLICATE KEY UPDATE title = VALUES(title), skill = VALUES(skill), level = VALUES(level);

INSERT INTO questions (id, question_set_id, seq, type, content_json, answer_json, explanation_json, created_at)
VALUES
  ('b0000000-0000-4000-8000-000000000001', 'a0000000-0000-4000-8000-000000000001', 1, 'TRUE_FALSE_NOT_GIVEN',
   '{"prompt": "The island of Singapore has been independent since 1965.", "options": ["TRUE", "FALSE", "NOT GIVEN"]}',
   '{"value": "TRUE"}',
   '{"text": "Singapore became independent in 1965 - a date the passage states directly."}',
   '2026-12-24 08:00:01.000'),
  ('b0000000-0000-4000-8000-000000000002', 'a0000000-0000-4000-8000-000000000001', 2, 'TRUE_FALSE_NOT_GIVEN',
   '{"prompt": "Singapore''s population doubled between 2000 and 2020.", "options": ["TRUE", "FALSE", "NOT GIVEN"]}',
   '{"value": "NOT GIVEN"}',
   '{"text": "The passage never compares the population of those two years, so the claim is not given."}',
   '2026-12-24 08:00:02.000'),
  ('b0000000-0000-4000-8000-000000000003', 'a0000000-0000-4000-8000-000000000001', 3, 'TRUE_FALSE_NOT_GIVEN',
   '{"prompt": "Most commuters in Singapore drive to work.", "options": ["TRUE", "FALSE", "NOT GIVEN"]}',
   '{"value": "FALSE"}',
   '{"text": "The passage says the majority use public transport, which contradicts the claim."}',
   '2026-12-24 08:00:03.000'),
  ('b0000000-0000-4000-8000-000000000004', 'a0000000-0000-4000-8000-000000000002', 1, 'SINGLE_CHOICE',
   '{"prompt": "According to the passage, the main purpose of the scheme is to ...", "options": ["reduce traffic", "raise taxes", "attract tourists", "train drivers"]}',
   '{"value": "A"}',
   '{"text": "Option A paraphrases ''cut congestion'', the stated aim."}',
   '2026-12-24 08:05:01.000'),
  ('b0000000-0000-4000-8000-000000000005', 'a0000000-0000-4000-8000-000000000002', 2, 'SINGLE_CHOICE',
   '{"prompt": "The word ''modest'' in line 12 is closest in meaning to ...", "options": ["huge", "limited", "expensive", "temporary"]}',
   '{"value": "B"}',
   '{"text": "''Modest'' here modifies growth and means limited in size."}',
   '2026-12-24 08:05:02.000')
ON DUPLICATE KEY UPDATE content_json = VALUES(content_json), answer_json = VALUES(answer_json),
                        explanation_json = VALUES(explanation_json), type = VALUES(type);
