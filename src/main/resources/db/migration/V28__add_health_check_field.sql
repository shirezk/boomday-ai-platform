-- V28: 模型健康检查字段与索引优化
-- 注: last_health_status / last_health_time 字段已在 V8 中添加, 此迁移用于:
--   1. 幂等确保字段存在(防止部分环境遗漏)
--   2. 添加 last_health_time 索引, 优化定时探活与按时间排序查询

-- 幂等添加 last_health_status 字段(若已存在则跳过)
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_llm_model' AND COLUMN_NAME = 'last_health_status');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE sys_llm_model ADD COLUMN last_health_status VARCHAR(20) NULL COMMENT ''最近健康状态: healthy/unhealthy/unknown''',
    'SELECT ''last_health_status already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 幂等添加 last_health_time 字段(若已存在则跳过)
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_llm_model' AND COLUMN_NAME = 'last_health_time');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE sys_llm_model ADD COLUMN last_health_time DATETIME NULL COMMENT ''最近检查时间''',
    'SELECT ''last_health_time already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 添加 last_health_time 索引(若已存在则跳过)
SET @idx_exists := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_llm_model' AND INDEX_NAME = 'idx_last_health_time');
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE sys_llm_model ADD INDEX idx_last_health_time (last_health_time)',
    'SELECT ''idx_last_health_time already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
