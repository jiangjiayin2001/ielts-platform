-- V10__identity_and_roles.sql
-- Purpose: M1-1 identity base schema (4 tables) for the
--          register -> login -> refresh -> logout -> me authentication slice,
--          plus the minimal two-role model (STUDENT / ADMIN) and the admin
--          access audit trail.
--
-- Scope decision (2026-12-24, C4 / D12-D14): teacher and institution features are
-- removed from the product. There is no tenant, no membership, no per-tenant RBAC.
-- Authority is a single role column; a future fine-grained model needs a new ADR.
--
-- Tables (creation order follows foreign-key dependencies):
--   1. users
--   2. user_profiles
--   3. refresh_tokens
--   4. audit_logs
--
-- Depends on:
--   - ADR-0001 (Monorepo and independent API Gateway)
--   - ADR-0002 (Java/Python service communication and data ownership)
--   - ADR-0003 (Authentication token strategy: opaque SHA-256 refresh, family
--     rotation, reuse detection, HS256 short-lived access token)
--   - contracts/openapi/platform.yaml (M1-1 frozen authentication contract)
--   - docs/backlog/M1-1-auth.md (T02, T04)
--
-- Conventions:
--   - InnoDB, utf8mb4 / utf8mb4_0900_ai_ci on every table.
--   - All datetime columns are DATETIME(3) storing UTC (never TIMESTAMP).
--   - Explicitly named foreign keys use ON DELETE RESTRICT ON UPDATE RESTRICT.
--   - No triggers, stored procedures, business seed data, or DROP statements.
--   - role is a constrained vocabulary, not free text: the CHECK constraint is the
--     database-level single source of truth and the Java enum mirrors it.
--
-- Rollback strategy:
--   MySQL DDL cannot be rolled back by a transaction. Rolling back V10 relies on
--   a downward migration V10R (drop tables in reverse dependency order) or
--   rebuilding the environment from a clean MySQL volume/backup.
--   V10 was rewritten before the first shared-environment deployment, so the
--   local development database is rebuilt instead of repaired (decision C4).
--   Once V1-V10 are deployed to any shared environment they become immutable.

CREATE TABLE users (
  id CHAR(36) NOT NULL,
  email VARCHAR(255) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  role VARCHAR(20) NOT NULL DEFAULT 'STUDENT',
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME(3) NOT NULL,
  updated_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_users_email (email),
  KEY idx_users_role_created (role, created_at),
  CONSTRAINT ck_users_role CHECK (role IN ('STUDENT', 'ADMIN')),
  CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE user_profiles (
  user_id CHAR(36) NOT NULL,
  display_name VARCHAR(50) NOT NULL,
  `timezone` VARCHAR(64) NOT NULL DEFAULT 'Asia/Shanghai',
  locale VARCHAR(10) NOT NULL DEFAULT 'zh-CN',
  created_at DATETIME(3) NOT NULL,
  updated_at DATETIME(3) NOT NULL,
  PRIMARY KEY (user_id),
  CONSTRAINT fk_user_profiles_user_id FOREIGN KEY (user_id)
    REFERENCES users (id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE refresh_tokens (
  id CHAR(36) NOT NULL,
  user_id CHAR(36) NOT NULL,
  token_hash CHAR(64) NOT NULL,
  family_id CHAR(36) NOT NULL,
  expires_at DATETIME(3) NOT NULL,
  revoked_at DATETIME(3) NULL,
  replaced_by CHAR(36) NULL,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_refresh_tokens_token_hash (token_hash),
  KEY idx_refresh_tokens_user_expires (user_id, expires_at),
  KEY idx_refresh_tokens_family_id (family_id),
  CONSTRAINT fk_refresh_tokens_user_id FOREIGN KEY (user_id)
    REFERENCES users (id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Audit trail for authentication events and for every admin access to learner
-- data. Actor and target are intentionally NOT foreign keys: an audit record must
-- outlive account removal, and a RESTRICT constraint would otherwise block it.
-- Never store passwords, password hashes, tokens or full PII in action/resource_id.
CREATE TABLE audit_logs (
  id CHAR(36) NOT NULL,
  actor_user_id CHAR(36) NULL,
  actor_role VARCHAR(20) NULL,
  action VARCHAR(64) NOT NULL,
  target_user_id CHAR(36) NULL,
  result VARCHAR(20) NOT NULL,
  ip_address VARCHAR(45) NULL,
  trace_id VARCHAR(32) NULL,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_audit_logs_actor_created (actor_user_id, created_at),
  KEY idx_audit_logs_target_created (target_user_id, created_at),
  KEY idx_audit_logs_created (created_at),
  CONSTRAINT ck_audit_logs_result CHECK (result IN ('SUCCESS', 'FAILURE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
