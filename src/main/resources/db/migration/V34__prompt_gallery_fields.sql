-- ============================================================
-- V34__prompt_gallery_fields.sql
-- 扩展 sys_prompt 表：C端提示词模板库所需字段
-- 新增: category(分类) / tags(标签) / usage_count(模板使用次数) / is_public(是否对C端可见)
-- 注: variables 字段已在 V14 中添加,此处不重复
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- 幂等模式: 参考 V28,使用 information_schema 检查列是否存在
-- ============================================================

-- 幂等添加 category 字段(若已存在则跳过)
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_prompt' AND COLUMN_NAME = 'category');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE sys_prompt ADD COLUMN category VARCHAR(64) NULL COMMENT ''分类: 如 文案/视频/语音/办公/数据 等''',
    'SELECT ''category already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 幂等添加 tags 字段(若已存在则跳过)
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_prompt' AND COLUMN_NAME = 'tags');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE sys_prompt ADD COLUMN tags VARCHAR(255) NULL COMMENT ''标签(逗号分隔): 如 小红书,种草,爆款''',
    'SELECT ''tags already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 幂等添加 usage_count 字段(若已存在则跳过)
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_prompt' AND COLUMN_NAME = 'usage_count');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE sys_prompt ADD COLUMN usage_count INT NOT NULL DEFAULT 0 COMMENT ''模板被使用次数(C端模板库点击使用)''',
    'SELECT ''usage_count already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 幂等添加 is_public 字段(若已存在则跳过)
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_prompt' AND COLUMN_NAME = 'is_public');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE sys_prompt ADD COLUMN is_public TINYINT NOT NULL DEFAULT 1 COMMENT ''是否对C端可见: 1公开 0内部(系统/兜底模板默认0)''',
    'SELECT ''is_public already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 幂等添加 is_public 索引(若已存在则跳过)
SET @idx_exists := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_prompt' AND INDEX_NAME = 'idx_prompt_is_public');
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE sys_prompt ADD INDEX idx_prompt_is_public (is_public)',
    'SELECT ''idx_prompt_is_public already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 幂等添加 category 索引(若已存在则跳过,加速分类筛选查询)
SET @idx_exists := (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_prompt' AND INDEX_NAME = 'idx_prompt_category');
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE sys_prompt ADD INDEX idx_prompt_category (category)',
    'SELECT ''idx_prompt_category already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 默认将 system/user 类型的内部提示词标记为非公开(兜底 default 也设为非公开)
-- 仅将业务可对外展示的提示词保留 is_public=1,后续由管理员通过 Admin 接口维护
UPDATE sys_prompt SET is_public = 0 WHERE prompt_type = 'default';
