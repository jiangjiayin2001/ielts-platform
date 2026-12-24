-- V13__practice_indexes.sql
-- Serves PracticeMapper.xml selectSubmittedHistory: one learner's submitted attempts ordered by
-- submitted_at DESC, id DESC and bounded by LIMIT; V12's (user_id, started_at) cannot cover it.
-- status precedes submitted_at because equality columns come before ordering columns in a
-- composite index, so MySQL reads the ordered rows from the index without a filesort.
ALTER TABLE practice_sessions
    ADD INDEX idx_practice_sessions_user_status_submitted (user_id, status, submitted_at, id);
