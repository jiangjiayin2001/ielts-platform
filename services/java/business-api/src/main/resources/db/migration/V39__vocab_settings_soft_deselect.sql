-- V39__vocab_settings_soft_deselect.sql
-- Purpose: 词书「取消选择」从 DELETE 改成软删除（T72）。
--
-- 为什么要改：
--   老实现 deselectBooksExcept 直接 DELETE vocab_settings 行，于是学员为这本书调过的
--   new_per_day / review_per_day / target_retention / study_scope 在取消一刻全部丢失，
--   重新选回来只能吃默认值（15 / 200 / 0.9 / ALL）。这与「取消只是不学，不是清空设置」
--   的产品语义不符，也让「取消再选回」变成有损操作。
--
-- 改法：
--   加一列 deselected_at，NULL = 当前已选；非空 = 曾选过、现在处于「已取消」状态。
--   取消选择改为 UPDATE ... SET deselected_at = now()，行与计划数字都保留；
--   重新选择时把 deselected_at 置回 NULL，计划数字原样复用。
--   所有「是否已选」的读取都必须带 deselected_at IS NULL，否则会把收藏夹里的历史计划
--   当成已选，导致入口状态误判 —— 见 VocabularyMapper.xml 里各条 select 的注释。
--
-- Rollback strategy:
--   反转：UPDATE vocab_settings SET deselected_at = NULL; 然后 DROP COLUMN。
--   注意回滚会把「已取消」的行重新算成已选，需自行按业务判断是否先删这些行。
--
-- Append-only: V1-V38 are not modified.

ALTER TABLE vocab_settings
    ADD COLUMN deselected_at TIMESTAMP NULL DEFAULT NULL AFTER selected_at;

-- 「当前已选的计划」是按 user 全表扫的高频查询，加个覆盖 (user_id, deselected_at)。
CREATE INDEX idx_vocab_settings_user_selected ON vocab_settings (user_id, deselected_at);
