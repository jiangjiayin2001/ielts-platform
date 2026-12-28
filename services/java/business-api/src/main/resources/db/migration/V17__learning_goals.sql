-- V17__learning_goals.sql
-- Purpose: 学员学习目标表 learning_goals（一学员一行，user_id 为主键）：
--   1. 目标总分与听力 / 阅读 / 写作 / 口语四科目标分（0.0–9.0，0.5 步进，由服务层校验）。
--   2. 考试日期 exam_date（允许过去日期，由接口如实返回剩余天数）。
--   3. 每日可学时长 daily_minutes（15–720 分钟）。
--
-- Design notes（设计说明）:
--   * 无租户 / 无机构列：归属只认 user_id，永远取自访问令牌，不接收客户端传入的学员编号。
--   * user_id 同时是主键，天然保证「一学员一行」；PUT 整份覆盖通过 PRIMARY KEY 的 upsert 完成。
--   * 所有列可空：从未设置或整份清空时保留一行空目标，GET 返回 200 与 null 字段，而不是 404。
--   * 每个时间列都是 DATETIME(3) 存储 UTC；exam_date 是无时区的日历日期。
--   * 删除用户级联删除目标行，不留下孤儿数据。
--   * 约束在数据库层再兜底一次：目标分 0–9，每日时长 15–720。
--
-- Rollback strategy（回滚说明，MySQL DDL 不走事务）:
--   DROP TABLE learning_goals;
--   删除会丢失所有学员的学习目标，共享环境必须先有备份并经过审批。
--
-- Append-only：不修改 V1–V16。

CREATE TABLE learning_goals (
    user_id           CHAR(36)     NOT NULL COMMENT '学员用户编号，主键，外键指向 users.id',
    target_overall    DECIMAL(3,1) NULL COMMENT '目标总分（0.0–9.0）',
    target_listening  DECIMAL(3,1) NULL COMMENT '听力目标分（0.0–9.0）',
    target_reading    DECIMAL(3,1) NULL COMMENT '阅读目标分（0.0–9.0）',
    target_writing    DECIMAL(3,1) NULL COMMENT '写作目标分（0.0–9.0）',
    target_speaking   DECIMAL(3,1) NULL COMMENT '口语目标分（0.0–9.0）',
    exam_date         DATE         NULL COMMENT '考试日期（可为过去日期）',
    daily_minutes     INT          NULL COMMENT '每日可学时长（15–720 分钟）',
    created_at        DATETIME(3)  NOT NULL COMMENT '创建时间（UTC）',
    updated_at        DATETIME(3)  NOT NULL COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (user_id),
    CONSTRAINT fk_learning_goals_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_learning_goals_target_overall
        CHECK (target_overall IS NULL OR (target_overall >= 0 AND target_overall <= 9)),
    CONSTRAINT ck_learning_goals_target_listening
        CHECK (target_listening IS NULL OR (target_listening >= 0 AND target_listening <= 9)),
    CONSTRAINT ck_learning_goals_target_reading
        CHECK (target_reading IS NULL OR (target_reading >= 0 AND target_reading <= 9)),
    CONSTRAINT ck_learning_goals_target_writing
        CHECK (target_writing IS NULL OR (target_writing >= 0 AND target_writing <= 9)),
    CONSTRAINT ck_learning_goals_target_speaking
        CHECK (target_speaking IS NULL OR (target_speaking >= 0 AND target_speaking <= 9)),
    CONSTRAINT ck_learning_goals_daily_minutes
        CHECK (daily_minutes IS NULL OR (daily_minutes BETWEEN 15 AND 720))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '学员学习目标（目标分、考试日期、每日可学时长）';
