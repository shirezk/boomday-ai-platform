-- V99: 功能码与权限码对齐
-- 为仅登记了积分功能码、缺少对应权限码的功能补充权限，并授权给付费会员等级。
-- 已存在的权限使用 NOT EXISTS 守卫，重复执行不会报错。

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:security_audit', '代码安全审计', '代码安全审计', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:security_audit');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:canvas_animate', 'Canvas动画', 'Canvas动画生成', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:canvas_animate');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:audit_text', '文本审核', '文本内容审核', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:audit_text');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:audit_image', '图像审核', '图像内容审核', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:audit_image');

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'super_admin'
  AND p.code IN ('user:security_audit', 'user:canvas_animate', 'user:audit_text', 'user:audit_image')
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp
                  WHERE rp.role_id = r.id AND rp.permission_id = p.id);

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:security_audit')
WHERE level IN (2, 3, 4)
  AND JSON_SEARCH(permission_codes, 'one', 'user:security_audit') IS NULL;

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:canvas_animate')
WHERE level IN (2, 3, 4)
  AND JSON_SEARCH(permission_codes, 'one', 'user:canvas_animate') IS NULL;

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:audit_text')
WHERE level IN (2, 3, 4)
  AND JSON_SEARCH(permission_codes, 'one', 'user:audit_text') IS NULL;

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:audit_image')
WHERE level IN (2, 3, 4)
  AND JSON_SEARCH(permission_codes, 'one', 'user:audit_image') IS NULL;
