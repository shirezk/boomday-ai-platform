-- V9: 管理员-角色关联表(RBAC针对sys_admin)
CREATE TABLE IF NOT EXISTS sys_admin_role (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    admin_id BIGINT NOT NULL COMMENT '管理员ID',
    role_id BIGINT NOT NULL COMMENT '角色ID',
    UNIQUE KEY uk_admin_role (admin_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='管理员-角色关联';

-- 为现有管理员默认分配超级管理员角色
INSERT INTO sys_admin_role (admin_id, role_id)
SELECT a.id, r.id FROM sys_admin a, sys_role r
WHERE r.code = 'super_admin'
AND NOT EXISTS (SELECT 1 FROM sys_admin_role ar WHERE ar.admin_id = a.id AND ar.role_id = r.id);
