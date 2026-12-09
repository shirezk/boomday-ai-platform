-- V40: 为平台账号表添加 AiToEarn accountId 字段
-- 用于存储 AiToEarn 开放平台返回的账号标识，发布内容时需要此 ID 关联目标账号

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'aitoearn_platform_account'
    AND COLUMN_NAME = 'aitoearn_account_id');
SET @sql = IF(@col_exists = 0,
  'ALTER TABLE aitoearn_platform_account ADD COLUMN aitoearn_account_id VARCHAR(128) NULL COMMENT ''AiToEarn账号ID'' AFTER platform',
  'SELECT ''column aitoearn_account_id already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
