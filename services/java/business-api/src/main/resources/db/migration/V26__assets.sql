-- V26__assets.sql
-- Purpose: T55 file uploads for the admin console (audio, images and PDFs).
--   1. New table assets: one row per uploaded file. The binary lives on the storage volume
--      under {app.storage.root}/yyyy/MM/{uuid}.{ext}; storage_path is the path relative to that
--      root (never an absolute path and never a public URL).
--   2. kind vocabulary is AUDIO / IMAGE / PDF. mime_type is the server-validated MIME type
--      (never trusted from the extension), checksum_sha256 is the hex digest of the stored
--      bytes and original_name is the sanitised client file name.
--   3. uploaded_by is intentionally NOT a foreign key (same trade-off as ops_events): recording
--      an upload must never fail because a user row was removed. No foreign keys at all.
--
-- Depends on:
--   - V1-V25 are left untouched (append-only migration).
--
-- Rollback strategy (MySQL DDL is not transactional):
--   Take a backup before running on a shared environment, then:
--     DROP TABLE assets;
--   Dropping the table discards the metadata; the files on the storage volume are orphaned and
--   must be removed separately.

CREATE TABLE assets (
  id            CHAR(36)     NOT NULL PRIMARY KEY,
  kind          VARCHAR(16)  NOT NULL,          -- AUDIO / IMAGE / PDF
  mime_type     VARCHAR(100) NOT NULL,
  size_bytes    BIGINT       NOT NULL,
  checksum_sha256 CHAR(64)   NOT NULL,
  original_name VARCHAR(255) NOT NULL,
  storage_path  VARCHAR(255) NOT NULL,          -- 相对 storage root 的路径（yyyy/MM/uuid.ext）
  uploaded_by   CHAR(36)     NULL,
  created_at    DATETIME(3)  NOT NULL,
  KEY idx_assets_kind_created (kind, created_at),
  KEY idx_assets_uploaded_by (uploaded_by)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
