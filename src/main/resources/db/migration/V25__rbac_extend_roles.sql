-- ============================================================
-- V25__rbac_extend_roles.sql
-- 第三阶段 Task20: 扩展 RBAC 角色体系 + 新增 Admin 模块权限
-- 依赖: V7__rbac_role_tables.sql (sys_role/sys_role_permission/sys_user_role)
--       V10__admin_permissions.sql (sys_permission)
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- 幂等: 所有 INSERT 均使用 NOT EXISTS 守卫
-- ============================================================

-- ----------------------------
-- 1. 扩展角色: 新增 3 个角色 (ai_trainer/customer_service_lead/auditor)
-- ----------------------------
INSERT INTO sys_role (code, name, description)
SELECT 'ai_trainer', 'AI训练师', '负责AI模型训练、知识库维护、提示词调优'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE code = 'ai_trainer');

INSERT INTO sys_role (code, name, description)
SELECT 'customer_service_lead', '客服主管', '负责客服会话监控、用户反馈处理、转人工调度'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE code = 'customer_service_lead');

INSERT INTO sys_role (code, name, description)
SELECT 'auditor', '审计员', '负责操作日志审计、财务对账、合规检查(只读权限)'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE code = 'auditor');

-- ----------------------------
-- 2. 新增第三阶段 Admin 模块权限项
-- ----------------------------
INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:finance:view', '财务中心-查看', '查看财务中心页面', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:finance:view');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:finance:export', '财务中心-导出', '导出财务账单数据', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:finance:export');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:alerts:view', '监控告警-查看', '查看告警中心页面', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:alerts:view');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:alerts:handle', '监控告警-处理', '确认/解决告警', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:alerts:handle');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:logs:view', '操作日志-查看', '查看操作日志页面', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:logs:view');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:safety:view', '内容安全-查看', '查看内容安全管理页面', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:safety:view');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:safety:edit', '内容安全-编辑', '管理敏感词、处理举报', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:safety:edit');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:config:view', '平台配置-查看', '查看平台配置中心页面', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:config:view');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:config:edit', '平台配置-编辑', '更新计费规则/会员配置/系统参数', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:config:edit');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'admin:market:view', '营销市场-查看', '查看营销市场数据页面', '管理后台'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'admin:market:view');

-- ----------------------------
-- 3. 为超级管理员分配全部新增权限
-- ----------------------------
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'super_admin'
  AND p.code IN (
    'admin:finance:view','admin:finance:export',
    'admin:alerts:view','admin:alerts:handle',
    'admin:logs:view',
    'admin:safety:view','admin:safety:edit',
    'admin:config:view','admin:config:edit',
    'admin:market:view'
  )
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- ----------------------------
-- 4. 为审计员角色分配日志/财务查看/告警查看(只读)权限
-- ----------------------------
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'auditor'
  AND p.code IN (
    'admin:dashboard:view',
    'admin:logs:view',
    'admin:finance:view',
    'admin:alerts:view',
    'admin:tasks:view',
    'admin:monitor:view'
  )
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- ----------------------------
-- 5. 为 AI 训练师分配模型/提示词/知识库相关权限
-- ----------------------------
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'ai_trainer'
  AND p.code IN (
    'admin:dashboard:view',
    'admin:llmModels:view','admin:llmModels:health',
    'admin:prompts:view','admin:prompts:create','admin:prompts:edit','admin:prompts:version',
    'admin:tasks:view',
    'admin:monitor:view'
  )
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- ----------------------------
-- 6. 为客服主管分配会话/反馈/用户相关权限
-- ----------------------------
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'customer_service_lead'
  AND p.code IN (
    'admin:dashboard:view',
    'admin:users:view',
    'admin:tasks:view',
    'admin:alerts:view',
    'admin:safety:view'
  )
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);
