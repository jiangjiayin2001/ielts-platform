-- V28__vocab_folders.sql
-- Purpose: 生词本分类（学员自建，不硬编码固定枚举）：
--   1. vocab_folders 存每个学员自己的分类，同一学员内名字唯一，sort_order 预留手工排序。
--   2. vocab_favorites 增加 folder_id：NULL 表示未分类；分类被删除时词条保留、自动回到未分类
--      （ON DELETE SET NULL），绝不能因为删分类把学员收藏的词一起删掉。
--   3. 删除分类不级联删除收藏，是这一版刻意的行为，改语义前必须先确认产品口径。
--
-- Rollback strategy (MySQL DDL is not transactional):
--   ALTER TABLE vocab_favorites DROP FOREIGN KEY fk_vocab_favorites_folder,
--     DROP KEY idx_vocab_favorites_folder, DROP COLUMN folder_id;
--   DROP TABLE vocab_folders;
--   回滚会丢失所有分类归属（收藏本身保留）。
--
-- Append-only: V1-V27 are not modified.

CREATE TABLE vocab_folders (
    id         CHAR(36)     NOT NULL,
    user_id    CHAR(36)     NOT NULL,
    name       VARCHAR(40)  NOT NULL,
    sort_order INT          NOT NULL DEFAULT 0,
    created_at DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_vocab_folders (user_id, name),
    KEY idx_vocab_folders_user (user_id, sort_order, created_at),
    CONSTRAINT fk_vocab_folders_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

ALTER TABLE vocab_favorites
    ADD COLUMN folder_id CHAR(36) NULL AFTER word_id,
    ADD KEY idx_vocab_favorites_folder (folder_id),
    ADD CONSTRAINT fk_vocab_favorites_folder
        FOREIGN KEY (folder_id) REFERENCES vocab_folders (id) ON DELETE SET NULL;
