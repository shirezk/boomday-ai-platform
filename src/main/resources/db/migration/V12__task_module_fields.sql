-- ============================================================
-- V12__task_module_fields.sql
-- 扩展 gen_task 表：模块化任务管理字段(模块/类型/输出/父子任务/会话)
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

ALTER TABLE gen_task ADD COLUMN module VARCHAR(32) NOT NULL DEFAULT 'marketing' COMMENT '所属模块: marketing/chatbot/data/audit/voice/office/code/translate';
ALTER TABLE gen_task ADD COLUMN task_type VARCHAR(64) NOT NULL DEFAULT 'content_generate' COMMENT '任务类型';
ALTER TABLE gen_task ADD COLUMN output_url VARCHAR(500) NULL COMMENT '输出文件URL(图片/视频/音频)';
ALTER TABLE gen_task ADD COLUMN credit_cost_detail JSON NULL COMMENT '积分消耗明细';
ALTER TABLE gen_task ADD COLUMN parent_task_id BIGINT NULL COMMENT '父任务ID';
ALTER TABLE gen_task ADD COLUMN session_id BIGINT NULL COMMENT '关联会话ID(客服对话)';

ALTER TABLE gen_task ADD INDEX idx_module_type (module, task_type);
ALTER TABLE gen_task ADD INDEX idx_parent_task (parent_task_id);
ALTER TABLE gen_task ADD INDEX idx_session (session_id);
