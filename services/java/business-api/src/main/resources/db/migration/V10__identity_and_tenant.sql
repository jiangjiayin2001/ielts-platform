-- V10__identity_and_tenant.sql
-- Purpose: M1-1 / T02 identity and tenant base schema (10 tables) for the
--          register -> login -> refresh -> logout -> me authentication slice.
-- Tables (creation order follows foreign-key dependencies):
--   1. users
--   2. user_profiles
--   3. tenants
--   4. tenant_memberships
--   5. roles
--   6. permissions
--   7. role_permissions
--   8. membership_roles
--   9. refresh_tokens
--  10. audit_logs
-- Depends on:
--   - ADR-0001 (Monorepo and independent API Gateway)
--   - ADR-0002 (Java/Python service communication and data ownership)
--   - ADR-0003 (Authentication token strategy: opaque SHA-256 refresh, family
--     rotation, reuse detection, HS256 short-lived access token)
--   - contracts/openapi/platform.yaml (M1-1 frozen authentication contract)
--   - docs/backlog/M1-1-auth.md (T02)
-- Conventions:
--   - InnoDB, utf8mb4 / utf8mb4_0900_ai_ci on every table.
--   - All datetime columns are DATETIME(3) storing UTC (never TIMESTAMP).
--   - Explicitly named foreign keys use ON DELETE RESTRICT ON UPDATE RESTRICT.
--   - No triggers, stored procedures, business seed data, or DROP statements.
-- Rollback strategy:
--   MySQL DDL cannot be rolled back by a transaction. Rolling back V10 relies on
--   a downward migration V10R (drop tables in reverse dependency order) or
--   rebuilding the environment from a clean MySQL volume/backup. Do not run
--   Flyway repair against a shared or production database.

CREATE TABLE users (
  id CHAR(36) NOT NULL,
  email VARCHAR(255) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME(3) NOT NULL,
  updated_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_users_email (email),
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

CREATE TABLE tenants (
  id CHAR(36) NOT NULL,
  name VARCHAR(100) NOT NULL,
  `type` VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME(3) NOT NULL,
  updated_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_tenants_type CHECK (`type` IN ('PERSONAL', 'ORG')),
  CONSTRAINT ck_tenants_status CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tenant_memberships (
  id CHAR(36) NOT NULL,
  tenant_id CHAR(36) NOT NULL,
  user_id CHAR(36) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  joined_at DATETIME(3) NOT NULL,
  created_at DATETIME(3) NOT NULL,
  updated_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_tenant_memberships_tenant_user (tenant_id, user_id),
  KEY idx_tenant_memberships_user_id (user_id),
  CONSTRAINT ck_tenant_memberships_status CHECK (status IN ('ACTIVE', 'DISABLED')),
  CONSTRAINT fk_tenant_memberships_tenant_id FOREIGN KEY (tenant_id)
    REFERENCES tenants (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_tenant_memberships_user_id FOREIGN KEY (user_id)
    REFERENCES users (id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE roles (
  id CHAR(36) NOT NULL,
  tenant_id CHAR(36) NOT NULL,
  code VARCHAR(50) NOT NULL,
  name VARCHAR(50) NOT NULL,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_roles_tenant_code (tenant_id, code),
  CONSTRAINT fk_roles_tenant_id FOREIGN KEY (tenant_id)
    REFERENCES tenants (id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE permissions (
  id CHAR(36) NOT NULL,
  code VARCHAR(100) NOT NULL,
  description VARCHAR(255) NULL,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_permissions_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE role_permissions (
  role_id CHAR(36) NOT NULL,
  permission_id CHAR(36) NOT NULL,
  PRIMARY KEY (role_id, permission_id),
  CONSTRAINT fk_role_permissions_role_id FOREIGN KEY (role_id)
    REFERENCES roles (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_role_permissions_permission_id FOREIGN KEY (permission_id)
    REFERENCES permissions (id) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE membership_roles (
  membership_id CHAR(36) NOT NULL,
  role_id CHAR(36) NOT NULL,
  PRIMARY KEY (membership_id, role_id),
  CONSTRAINT fk_membership_roles_membership_id FOREIGN KEY (membership_id)
    REFERENCES tenant_memberships (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_membership_roles_role_id FOREIGN KEY (role_id)
    REFERENCES roles (id) ON DELETE RESTRICT ON UPDATE RESTRICT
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

CREATE TABLE audit_logs (
  id CHAR(36) NOT NULL,
  tenant_id CHAR(36) NULL,
  actor_user_id CHAR(36) NULL,
  action VARCHAR(100) NOT NULL,
  resource_type VARCHAR(50) NULL,
  resource_id CHAR(36) NULL,
  result VARCHAR(20) NOT NULL,
  trace_id VARCHAR(32) NULL,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_audit_logs_tenant_created (tenant_id, created_at),
  KEY idx_audit_logs_actor_user_id (actor_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
