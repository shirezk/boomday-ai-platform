-- ============================================================
-- V13__llm_model_price_config.sql
-- 扩展 sys_llm_model 表：计费配置、降级模型、超时/并发限制、推荐标记、性能指标
-- 注: auto_fallback / last_health_status / last_health_time 已存在(V8)
-- model_type 实际在 V1-V10 迁移中缺失，本脚本补齐
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

ALTER TABLE sys_llm_model ADD COLUMN model_type VARCHAR(32) NOT NULL DEFAULT 'text' COMMENT '模型类型: text/asr/tts/voice_clone/voice_design/image/video/embedding';
ALTER TABLE sys_llm_model ADD COLUMN model_subtype VARCHAR(32) NULL COMMENT '子类型: text2image/text2video/chat/completion';
ALTER TABLE sys_llm_model ADD COLUMN price_config JSON NULL COMMENT '计费配置: {"type":"per_token"/"per_request"/"per_second"/"per_image", "price":0.01, "unit":1}';
ALTER TABLE sys_llm_model ADD COLUMN fallback_model_id BIGINT NULL COMMENT '降级模型ID';
ALTER TABLE sys_llm_model ADD COLUMN timeout_ms INT UNSIGNED NULL DEFAULT 30000 COMMENT '超时时间(毫秒)';
ALTER TABLE sys_llm_model ADD COLUMN max_tokens INT UNSIGNED NULL DEFAULT 4096 COMMENT '最大输出token数';
ALTER TABLE sys_llm_model ADD COLUMN concurrent_limit INT UNSIGNED NULL DEFAULT 10 COMMENT '并发限制';
ALTER TABLE sys_llm_model ADD COLUMN is_recommended TINYINT NOT NULL DEFAULT 0 COMMENT '是否推荐: 0否 1是';
ALTER TABLE sys_llm_model ADD COLUMN avg_response_ms INT UNSIGNED NULL COMMENT '平均响应时间(ms)';

ALTER TABLE sys_llm_model ADD INDEX idx_fallback (fallback_model_id);
