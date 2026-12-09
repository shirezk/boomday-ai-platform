-- ============================================================
-- V60__gen_task_platform_default.sql
-- 给 gen_task.platform 字段添加默认值，避免插入时报错
-- ============================================================

ALTER TABLE gen_task MODIFY COLUMN platform VARCHAR(64) DEFAULT '' COMMENT '目标平台';
