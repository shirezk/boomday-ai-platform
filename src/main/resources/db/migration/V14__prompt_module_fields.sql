-- ============================================================
-- V14__prompt_module_fields.sql
-- 扩展 sys_prompt 表：模块分类、变量定义、A/B测试、调用统计、状态管理
-- 注: prompt_type 字段已存在(V3),其含义为 system/user/default;
--     本次新增 module 字段用于模块分类,二者含义不同
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

ALTER TABLE sys_prompt ADD COLUMN module VARCHAR(32) NOT NULL DEFAULT 'marketing' COMMENT '所属模块: marketing/chatbot/data/audit/voice/office/code/translate/system';
ALTER TABLE sys_prompt ADD COLUMN variables JSON NULL COMMENT '变量定义: [{"name":"brand","type":"string","required":true,"description":"品牌名称"}]';
ALTER TABLE sys_prompt ADD COLUMN is_ab_test TINYINT NOT NULL DEFAULT 0 COMMENT '是否A/B测试: 0否 1是';
ALTER TABLE sys_prompt ADD COLUMN ab_test_config JSON NULL COMMENT 'A/B测试配置';
ALTER TABLE sys_prompt ADD COLUMN call_count BIGINT NOT NULL DEFAULT 0 COMMENT '调用次数';
ALTER TABLE sys_prompt ADD COLUMN avg_latency_ms INT UNSIGNED NULL COMMENT '平均延迟(ms)';
ALTER TABLE sys_prompt ADD COLUMN avg_rating DECIMAL(2,1) NULL COMMENT '平均评分(1-5)';
ALTER TABLE sys_prompt ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'published' COMMENT '状态: draft/published/offline';

ALTER TABLE sys_prompt ADD INDEX idx_module_code (module, code);
ALTER TABLE sys_prompt ADD INDEX idx_module_type (module, prompt_type);
