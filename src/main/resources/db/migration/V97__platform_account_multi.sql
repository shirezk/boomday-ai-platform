-- V97: 平台账号支持同一平台多账号
-- 1) 删除 user_id + platform 唯一约束，避免新授权覆盖旧账号
-- 2) 补充普通索引，保持按用户 + 平台查询性能

SET @uk_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'aitoearn_platform_account'
    AND INDEX_NAME = 'uk_user_platform');
SET @sql = IF(@uk_exists > 0,
  'ALTER TABLE aitoearn_platform_account DROP INDEX uk_user_platform',
  'SELECT ''index uk_user_platform not exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'aitoearn_platform_account'
    AND INDEX_NAME = 'idx_user_platform');
SET @sql = IF(@idx_exists = 0,
  'ALTER TABLE aitoearn_platform_account ADD KEY idx_user_platform (user_id, platform)',
  'SELECT ''index idx_user_platform already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
