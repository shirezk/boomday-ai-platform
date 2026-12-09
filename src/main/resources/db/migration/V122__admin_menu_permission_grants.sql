-- ============================================================
-- V122__admin_menu_permission_grants.sql
-- 管理端菜单与路由补齐细粒度权限码后，为既有非超管角色补授权，
-- 避免升级后原本可见的入口因缺少权限码而消失。
-- 幂等：均使用 NOT EXISTS 判断。
-- ============================================================

-- 运营角色：内容生产、审核、商业化与可观测入口
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'operation'
  AND p.code IN (
    'admin:data:view',
    'admin:channel:view','admin:channel:edit',
    'admin:voice:view','admin:voice:edit',
    'admin:points:view','admin:points:edit',
    'admin:audit:view','admin:audit:handle',
    'admin:publish:view','admin:publish:handle',
    'admin:safety:view','admin:safety:edit',
    'admin:membership:view','admin:membership:edit',
    'admin:market:view','admin:market:edit',
    'admin:mcp:view',
    'admin:queue:view',
    'admin:alerts:view',
    'admin:logs:view',
    'admin:finance:view',
    'admin:config:view',
    'admin:payment:view'
  )
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- 审计员：审核链路与数据看板只读
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'auditor'
  AND p.code IN (
    'admin:data:view',
    'admin:audit:view','admin:publish:view','admin:safety:view',
    'admin:membership:view','admin:queue:view','admin:config:view'
  )
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- AI 训练师：频道、音色、功能积分、MCP 与数据看板
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'ai_trainer'
  AND p.code IN (
    'admin:data:view',
    'admin:channel:view','admin:channel:edit',
    'admin:voice:view','admin:voice:edit',
    'admin:points:view','admin:points:edit',
    'admin:mcp:view'
  )
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- 客服主管：会员与审核只读，便于处理用户申诉
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'customer_service_lead'
  AND p.code IN (
    'admin:membership:view',
    'admin:audit:view',
    'admin:data:view'
  )
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- 财务角色：会员订单查看与财务相关入口
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'finance'
  AND p.code IN (
    'admin:membership:view',
    'admin:data:view',
    'admin:logs:view'
  )
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);
