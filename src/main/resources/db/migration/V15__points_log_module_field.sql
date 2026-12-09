-- ============================================================
-- V15__points_log_module_field.sql
-- 扩展 sys_points_log 表：订单关联、模块归属、操作人
-- 注: ref_task_id / ref_llm_model 字段已存在(V4),不再重复添加
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

ALTER TABLE sys_points_log ADD COLUMN order_id BIGINT NULL COMMENT '关联订单ID(充值时)';
ALTER TABLE sys_points_log ADD COLUMN module VARCHAR(32) NULL COMMENT '消耗所属模块';
ALTER TABLE sys_points_log ADD COLUMN created_by BIGINT NULL COMMENT '操作人(系统调整时为管理员ID)';

ALTER TABLE sys_points_log ADD INDEX idx_order_id (order_id);
ALTER TABLE sys_points_log ADD INDEX idx_module (module);
