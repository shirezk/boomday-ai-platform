-- V10: 管理后台页面+按钮权限定义

DELETE FROM sys_permission WHERE platform = '管理后台';

INSERT INTO sys_permission (code, name, description, platform) VALUES
('admin:dashboard:view',     '仪表盘-查看',   '查看仪表盘页面', '管理后台'),
('admin:users:view',         '用户管理-查看', '查看用户管理页面', '管理后台'),
('admin:users:create',       '用户管理-新增', '新增用户', '管理后台'),
('admin:users:edit',         '用户管理-编辑', '编辑用户', '管理后台'),
('admin:users:delete',       '用户管理-删除', '删除用户', '管理后台'),
('admin:users:recharge',     '用户管理-充值', '用户积分充值', '管理后台'),
('admin:admins:view',        '管理员管理-查看', '查看管理员管理页面', '管理后台'),
('admin:admins:create',      '管理员管理-新增', '新增管理员', '管理后台'),
('admin:admins:edit',        '管理员管理-编辑', '编辑管理员', '管理后台'),
('admin:admins:delete',      '管理员管理-删除', '删除管理员', '管理后台'),
('admin:admins:role',        '管理员管理-分配角色', '为管理员分配角色', '管理后台'),
('admin:roles:view',         '角色管理-查看', '查看角色管理页面', '管理后台'),
('admin:roles:create',       '角色管理-新增', '新增角色', '管理后台'),
('admin:roles:edit',         '角色管理-编辑', '编辑角色', '管理后台'),
('admin:roles:delete',       '角色管理-删除', '删除角色', '管理后台'),
('admin:roles:perm',         '角色管理-分配权限', '为角色分配权限', '管理后台'),
('admin:apiKeys:view',       'API Key-查看', '查看API Key管理页面', '管理后台'),
('admin:apiKeys:create',     'API Key-新增', '新增API Key', '管理后台'),
('admin:apiKeys:edit',       'API Key-编辑', '编辑API Key', '管理后台'),
('admin:apiKeys:delete',     'API Key-删除', '删除API Key', '管理后台'),
('admin:prompts:view',       '提示词配置-查看', '查看提示词配置页面', '管理后台'),
('admin:prompts:create',     '提示词配置-新增', '新增提示词', '管理后台'),
('admin:prompts:edit',       '提示词配置-编辑', '编辑提示词', '管理后台'),
('admin:prompts:delete',     '提示词配置-删除', '删除提示词', '管理后台'),
('admin:prompts:version',    '提示词配置-版本管理', '查看/回滚版本', '管理后台'),
('admin:llmModels:view',     'LLM模型-查看', '查看LLM模型配置页面', '管理后台'),
('admin:llmModels:create',   'LLM模型-新增', '新增模型', '管理后台'),
('admin:llmModels:edit',     'LLM模型-编辑', '编辑模型', '管理后台'),
('admin:llmModels:delete',   'LLM模型-删除', '删除模型', '管理后台'),
('admin:llmModels:health',   'LLM模型-健康检查', '测试连通/自动降级', '管理后台'),
('admin:mailConfigs:view',   '邮件配置-查看', '查看邮件配置页面', '管理后台'),
('admin:mailConfigs:edit',   '邮件配置-编辑', '编辑邮件配置', '管理后台'),
('admin:cases:view',         '案例库-查看', '查看案例库管理页面', '管理后台'),
('admin:cases:create',       '案例库-新增', '新增案例', '管理后台'),
('admin:cases:edit',         '案例库-编辑', '编辑案例', '管理后台'),
('admin:cases:delete',       '案例库-删除', '删除案例', '管理后台'),
('admin:tasks:view',         '任务审计-查看', '查看任务审计页面', '管理后台'),
('admin:monitor:view',       '系统监控-查看', '查看系统监控页面', '管理后台');

-- 为超级管理员角色分配全部管理后台权限
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'super_admin' AND p.platform = '管理后台'
AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- 为运营角色分配日常运营相关权限
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'operation' AND p.code IN (
    'admin:dashboard:view',
    'admin:users:view',
    'admin:prompts:view','admin:prompts:create','admin:prompts:edit','admin:prompts:version',
    'admin:cases:view','admin:cases:create','admin:cases:edit','admin:cases:delete',
    'admin:tasks:view',
    'admin:monitor:view'
)
AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- 为财务角色分配财务相关权限
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'finance' AND p.code IN (
    'admin:dashboard:view',
    'admin:users:view','admin:users:recharge',
    'admin:tasks:view'
)
AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- 为普通用户角色分配只读权限
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'normal' AND p.code LIKE '%:view' AND p.platform = '管理后台'
AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);
