-- ============================================================
-- V59__sync_feature_permissions.sql
-- 将 sys_feature_points 中的所有功能编码同步到 sys_permission 表
-- 确保权限体系统一以 feature_code 为基础
-- ============================================================

-- 插入所有功能积分配置中的功能编码到 sys_permission（忽略重复）
INSERT IGNORE INTO sys_permission (code, name, description, platform, create_time)
SELECT
    fp.feature_code,
    fp.feature_name,
    CONCAT('功能积分: ', fp.points_cost, '积分/次'),
    '用户端',
    NOW()
FROM sys_feature_points fp;
