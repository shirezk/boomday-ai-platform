-- ============================================================
-- V81__ecommerce_expansion_p0.sql
-- 电商功能扩展 P0: 新增4个独立功能码/权限码/会员权益
--   1. 电商详情页      user:ecommerce:detail_page   ecommerce:detail_page
--   2. 商品换背景      user:ecommerce:change_bg     ecommerce:change_bg
--   3. 商品白底图      user:ecommerce:white_bg      ecommerce:white_bg
--   4. 商品多视角图    user:ecommerce:multi_view    ecommerce:multi_view
-- 幂等处理:
--   sys_permission       NOT EXISTS 守卫
--   sys_feature_points   ON DUPLICATE KEY UPDATE
--   sys_role_permission  NOT EXISTS 守卫
--   membership_benefit   JSON_ARRAY_APPEND + JSON_SEARCH 守卫
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

-- ----------------------------
-- 1. 新增4个 C 端权限码 (platform='用户端')
-- ----------------------------
INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:ecommerce:detail_page', '电商-详情页', '多模块自由组合生成整套电商图文详情页', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:ecommerce:detail_page');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:ecommerce:change_bg', '电商-商品换背景', '商品主体不变,一键更换拍摄背景', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:ecommerce:change_bg');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:ecommerce:white_bg', '电商-商品白底图', '批量生成纯白底商品图,用于平台过审', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:ecommerce:white_bg');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:ecommerce:multi_view', '电商-商品多视角图', '按固定机位生成商品多视角图', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:ecommerce:multi_view');

-- ----------------------------
-- 2. 新增功能积分配置 (module='ecommerce', category='ai_create')
-- ----------------------------
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('ecommerce:detail_page', '电商-详情页', 'ecommerce', 'ai_create', 50, 1, '详情页整套生成单次消耗(最多12张)'),
('ecommerce:change_bg',   '电商-商品换背景', 'ecommerce', 'ai_create', 10, 1, '换背景单次消耗(4张)'),
('ecommerce:white_bg',    '电商-商品白底图', 'ecommerce', 'ai_create', 10, 1, '白底图单次消耗(最多10张)'),
('ecommerce:multi_view',  '电商-商品多视角图', 'ecommerce', 'ai_create', 15, 1, '多视角图单次消耗(最多8张)'),
('ecommerce:ai_write',    '电商-AI帮写', 'ecommerce', 'ai_create', 2, 1, 'AI帮写商品卖点单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module),
                        category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- ----------------------------
-- 3. 为超级管理员角色分配4个新权限
-- ----------------------------
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'super_admin'
  AND p.code IN ('user:ecommerce:detail_page', 'user:ecommerce:change_bg',
                 'user:ecommerce:white_bg', 'user:ecommerce:multi_view')
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp
                  WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- ----------------------------
-- 4. 会员权益追加权限码 (Pro / Pro+ / Ultra)
--    免费档(level=1)默认不追加,由管理员在后台按需授权
-- ----------------------------
UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:ecommerce:detail_page')
WHERE level IN (2,3,4)
  AND JSON_SEARCH(permission_codes, 'one', 'user:ecommerce:detail_page') IS NULL;

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:ecommerce:change_bg')
WHERE level IN (2,3,4)
  AND JSON_SEARCH(permission_codes, 'one', 'user:ecommerce:change_bg') IS NULL;

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:ecommerce:white_bg')
WHERE level IN (2,3,4)
  AND JSON_SEARCH(permission_codes, 'one', 'user:ecommerce:white_bg') IS NULL;

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:ecommerce:multi_view')
WHERE level IN (2,3,4)
  AND JSON_SEARCH(permission_codes, 'one', 'user:ecommerce:multi_view') IS NULL;
