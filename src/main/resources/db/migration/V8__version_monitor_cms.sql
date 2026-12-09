-- V8: 版本管理/监控/API统计/模型健康/案例CMS

CREATE TABLE IF NOT EXISTS sys_prompt_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    prompt_id BIGINT NOT NULL COMMENT '提示词ID',
    content MEDIUMTEXT NOT NULL COMMENT '版本内容',
    change_summary VARCHAR(500) NULL COMMENT '变更摘要',
    operator VARCHAR(100) NULL COMMENT '编辑人',
    version_no INT NOT NULL DEFAULT 1 COMMENT '版本号',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_prompt_id (prompt_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='提示词版本历史';

CREATE TABLE IF NOT EXISTS sys_api_call_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    api_key_id BIGINT NULL COMMENT 'API Key ID',
    provider VARCHAR(50) NULL COMMENT '服务商',
    success TINYINT NOT NULL DEFAULT 1 COMMENT '1成功 0失败',
    response_ms INT NULL COMMENT '响应耗时毫秒',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_api_key_date (api_key_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='API调用日志';

ALTER TABLE sys_llm_model ADD COLUMN auto_fallback TINYINT NOT NULL DEFAULT 0 COMMENT '自动降级: 1开启 0关闭';
ALTER TABLE sys_llm_model ADD COLUMN last_health_status VARCHAR(20) NULL COMMENT '最近健康状态: healthy/unhealthy/unknown';
ALTER TABLE sys_llm_model ADD COLUMN last_health_time DATETIME NULL COMMENT '最近检查时间';

ALTER TABLE case_library ADD COLUMN brand VARCHAR(100) NULL COMMENT '品牌';
ALTER TABLE case_library ADD COLUMN tags VARCHAR(500) NULL COMMENT '标签(逗号分隔)';
ALTER TABLE case_library ADD COLUMN image_url VARCHAR(500) NULL COMMENT '配图URL';
ALTER TABLE case_library ADD COLUMN source_task_id BIGINT NULL COMMENT '来源任务ID';
ALTER TABLE case_library ADD COLUMN enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否展示: 1是 0否';
