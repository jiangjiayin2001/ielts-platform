-- V25__account_security.sql
-- Purpose: T53a account security foundation.
--   1. users.status CHECK is widened to the account lifecycle vocabulary:
--      PENDING (reserved, not produced in this batch) / ACTIVE / DISABLED / LOCKED.
--      The legacy V11 value SUSPENDED is kept in the CHECK so existing suspended rows and the
--      admin student-management flow (StudentStatus.SUSPENDED) keep working until T53b.
--   2. New columns on users:
--      - must_change_password: 1 when the next login must be followed by a password change
--        (set by admin provisioning / password reset in T53b; cleared by PasswordChanged).
--      - failed_login_count: consecutive failed password attempts (reset on success/unlock).
--      - locked_until: UTC instant until which the account is locked (nullable).
--      - password_changed_at: UTC instant of the last successful password change (nullable).
--
-- Depends on:
--   - V10 (users + ck_users_status) and V11 (SUSPENDED vocabulary + idx_users_status_created)
--   - V1-V24 are left untouched (append-only migration).
--
-- Index note:
--   idx_users_status_created (status, created_at) already exists since V11, so V25 does not
--   recreate it (a duplicate key name would fail the migration).
--
-- Rollback strategy (MySQL DDL is not transactional):
--   Convert any rows in the new states first, then restore the V11 constraint and drop columns:
--     UPDATE users SET status = 'SUSPENDED' WHERE status IN ('PENDING', 'DISABLED', 'LOCKED');
--     ALTER TABLE users DROP CHECK ck_users_status;
--     ALTER TABLE users
--       ADD CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'SUSPENDED'));
--     ALTER TABLE users
--       DROP COLUMN must_change_password,
--       DROP COLUMN failed_login_count,
--       DROP COLUMN locked_until,
--       DROP COLUMN password_changed_at;
--   Take a backup before running a rollback on a shared environment.

ALTER TABLE users DROP CHECK ck_users_status;

ALTER TABLE users
    ADD CONSTRAINT ck_users_status
        CHECK (status IN ('PENDING', 'ACTIVE', 'DISABLED', 'LOCKED', 'SUSPENDED'));

ALTER TABLE users
    ADD COLUMN must_change_password TINYINT(1) NOT NULL DEFAULT 0,
    ADD COLUMN failed_login_count INT NOT NULL DEFAULT 0,
    ADD COLUMN locked_until DATETIME(3) NULL,
    ADD COLUMN password_changed_at DATETIME(3) NULL;
