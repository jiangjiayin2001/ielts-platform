-- V24__ops_events.sql
-- Purpose: T50 operations console storage (first batch).
--   1. users.role CHECK is widened to three roles: STUDENT / ADMIN / OPS. OPS is the
--      operations role: it only reads technical monitoring data and never manages business data.
--   2. New append-only table ops_events: one row per monitored business-api request, written by
--      the request audit filter and queried by the (T51) operations endpoints.
--
-- Depends on:
--   - V10 (users + ck_users_role)
--   - V1-V23 are left untouched (append-only migration).
--
-- Design trade-off (no foreign keys on ops_events):
--   actor_user_id is intentionally NOT a foreign key. Writing an operations event must never
--   fail because a user row was removed, and it must never hold or wait on a business
--   transaction. ops_events is append-only technical telemetry, so referential integrity
--   against business tables is deliberately not enforced.
--
-- Rollback strategy (MySQL DDL is not transactional):
--   Rows with role = 'OPS' must be re-assigned or removed before the old CHECK can be restored,
--   then:
--     DROP TABLE ops_events;
--     ALTER TABLE users DROP CHECK ck_users_role;
--     ALTER TABLE users ADD CONSTRAINT ck_users_role CHECK (role IN ('STUDENT', 'ADMIN'));
--   Take a backup before running a rollback on a shared environment.

-- 1. Widen the role vocabulary to three values (MySQL 8: DROP CHECK removes the named constraint).
ALTER TABLE users DROP CHECK ck_users_role;

ALTER TABLE users
    ADD CONSTRAINT ck_users_role CHECK (role IN ('STUDENT', 'ADMIN', 'OPS'));

-- 2. Append-only operations event log. No foreign keys on purpose (see header).
CREATE TABLE ops_events (
  id CHAR(36) NOT NULL,
  event_type VARCHAR(32) NOT NULL,
  level VARCHAR(8) NOT NULL,
  source VARCHAR(32) NOT NULL,
  actor_user_id CHAR(36) NULL,
  actor_role VARCHAR(20) NULL,
  http_method VARCHAR(8) NULL,
  http_path VARCHAR(255) NULL,
  http_status SMALLINT NULL,
  duration_ms INT NULL,
  trace_id VARCHAR(32) NULL,
  client_ip VARCHAR(45) NULL,
  message VARCHAR(500) NOT NULL,
  detail_json JSON NULL,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_ops_events_created (created_at),
  KEY idx_ops_events_level_created (level, created_at),
  KEY idx_ops_events_type_created (event_type, created_at),
  KEY idx_ops_events_path_created (http_path, created_at),
  CONSTRAINT ck_ops_events_level CHECK (level IN ('INFO', 'WARN', 'ERROR')),
  CONSTRAINT ck_ops_events_type CHECK (event_type IN (
    'HTTP_REQUEST', 'HTTP_SLOW', 'HTTP_CLIENT_ERROR', 'HTTP_SERVER_ERROR'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
