-- ============================================================
-- V18__admin_chatbot_permissions.sql
-- 管理后台-智能客服管理权限项,并分配给 super_admin 角色
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

INSERT INTO sys_permission (code, name, description, platform) VALUES
('admin:chatbot:kb',           '智能客服-知识库审核', '审核知识库文档', '管理后台'),
('admin:chatbot:dialogs',      '智能客服-对话抽检',   '抽检对话质量', '管理后台'),
('admin:chatbot:config',       '智能客服-配置审核',   '客服配置审核', '管理后台');

-- 为超级管理员分配新增权限
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'super_admin' AND p.code IN ('admin:chatbot:kb','admin:chatbot:dialogs','admin:chatbot:config')
AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);
