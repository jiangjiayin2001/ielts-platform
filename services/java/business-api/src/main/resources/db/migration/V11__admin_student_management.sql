-- V11__admin_student_management.sql
-- Purpose: Extend the V10 identity schema for administrator student management (T11):
--   1. Track the last successful login timestamp on users (last_login_at).
--   2. Replace the placeholder DISABLED status with the frozen SUSPENDED vocabulary
--      (StudentStatus: ACTIVE, SUSPENDED) so accounts are either usable or suspended.
--   3. Add lookup indexes for the admin list filter (status + created_at) and sorting
--      by last login (last_login_at).
--
-- Depends on:
--   - V10__identity_and_roles.sql (frozen; this file never edits V1-V10)
--   - D12 (two-role model STUDENT / ADMIN, CHECK constraint is the database source of truth)
--   - D13 (migrations are append-only: V1-V10 are immutable once deployed)
--   - D14 (admin access requires authorization, audit, masking, pagination/export caps)
--   - D17 (admin student management API frozen: four endpoints, ACTIVE <-> SUSPENDED)
--   - contracts/openapi/platform.yaml (tag Admin, schema StudentStatus)
--
-- Statement order note:
--   The legacy CHECK ck_users_status only allows ('ACTIVE', 'DISABLED'). It is dropped
--   BEFORE rewriting any legacy DISABLED rows to SUSPENDED, otherwise the UPDATE would
--   violate the old constraint on databases that already contain such rows. The new
--   CHECK is added after the data rewrite. All columns stay DATETIME(3) storing UTC.
--
-- Rollback strategy:
--   MySQL DDL is not transactional. Rolling back V11 requires an explicit downward
--   migration (or rebuilding the environment from a clean MySQL volume/backup):
--     1. ALTER TABLE users DROP INDEX idx_users_status_created, DROP INDEX idx_users_last_login;
--     2. ALTER TABLE users DROP CHECK ck_users_status;
--     3. UPDATE users SET status = 'DISABLED' WHERE status = 'SUSPENDED';
--     4. ALTER TABLE users ADD CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DISABLED'));
--     5. ALTER TABLE users DROP COLUMN last_login_at;
--     6. ALTER TABLE audit_logs DROP COLUMN note;
--   Rolling back loses recorded login timestamps and must not be run on a shared
--   environment without an approved data migration plan.
--
-- No DROP TABLE statements and no seed/business data in this migration.

ALTER TABLE users ADD COLUMN last_login_at DATETIME(3) NULL AFTER status;

ALTER TABLE users DROP CHECK ck_users_status;

UPDATE users SET status = 'SUSPENDED' WHERE status = 'DISABLED';

ALTER TABLE users ADD CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'SUSPENDED'));

CREATE INDEX idx_users_status_created ON users (status, created_at);

CREATE INDEX idx_users_last_login ON users (last_login_at);

-- D17 addendum: store the operator's non-secret suspension reason on the audit row itself
-- instead of only in application logs. VARCHAR(255) bounds free text; audit code truncates to
-- this length. No emails, passwords, tokens or request bodies may ever be written here.
ALTER TABLE audit_logs ADD COLUMN note VARCHAR(255) NULL AFTER trace_id;
