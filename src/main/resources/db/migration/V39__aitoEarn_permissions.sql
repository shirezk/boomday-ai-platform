-- ============================================================
-- V39__aitoEarn_permissions.sql
-- MCP 集成与队列监控 RBAC 权限点
-- 1. 新增 4 个管理后台权限项 (MCP 查看/保存, 队列查看/重试)
-- 2. 为超级管理员角色授予上述权限 (幂等)
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- 幂等: 所有 INSERT 均使用 NOT EXISTS 守卫
-- ============================================================

-- ----------------------------
-- 1. 新增 MCP 与队列监控权限项
--    platform='管理后台' 确保不会混入用户端
-- ----------------------------
INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:mcp:view', 'MCP配置-查看',
       '查看第三方集成MCP配置页面', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:mcp:view');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:mcp:save', 'MCP配置-保存',
       '保存MCP集成配置(地址/密钥/工具开关)', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:mcp:save');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:queue:view', '队列监控-查看',
       '查看队列监控页面', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:queue:view');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:queue:retry', '队列监控-重试',
       '重试失败的队列任务', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:queue:retry');

-- ----------------------------
-- 2. 为超级管理员角色授予新增权限 (幂等)
--    遵循 V10 模式：super_admin 拥有全部管理后台权限
-- ----------------------------
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r, sys_permission p
WHERE r.code = 'super_admin'
  AND p.code IN ('admin:mcp:view', 'admin:mcp:save', 'admin:queue:view', 'admin:queue:retry')
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_permission rp
      WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );
