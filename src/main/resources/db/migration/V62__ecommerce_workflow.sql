-- ============================================================
-- V62__ecommerce_workflow.sql
-- 电商商品详情页工作流 Task 1: 新增4个独立电商工作流功能码、权限码、会员权益预置
-- 1. 向 sys_permission 插入4个 C 端权限码(user:ecommerce:*)
-- 2. 向 sys_feature_points 插入4个功能积分配置(ecommerce:*)
-- 3. 为超级管理员角色分配4个新权限
-- 4. 更新 membership_benefit 4档 permission_codes(追加电商权限,完整重建数组)
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- 幂等: sys_permission/sys_role_permission 使用 NOT EXISTS 守卫;
--       sys_feature_points 使用 ON DUPLICATE KEY UPDATE;
--       membership_benefit UPDATE 天然幂等
-- 依赖: V45(membership_benefit 表) V47(C端权限码体系) V48(4档最终态 permission_codes)
-- ============================================================

-- ----------------------------
-- 1. 新增4个 C 端权限码 (platform='用户端')
-- ----------------------------
INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:ecommerce:product_set', '电商-商品套图', '生成电商商品7张标准套图(主图/白底/场景/细节/卖点)', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:ecommerce:product_set');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:ecommerce:aplus', '电商-A+详情', '生成亚马逊A+详情页图文模块(文案+配图)', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:ecommerce:aplus');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:ecommerce:wearing', '电商-服饰穿搭', '生成商品模特穿戴图(服饰/配饰)', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:ecommerce:wearing');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:ecommerce:replica', '电商-爆款图复刻', '提取爆款参考图风格并AI重绘生成同风格新图', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:ecommerce:replica');

-- ----------------------------
-- 2. 新增4个功能积分配置 (category='ai_create', module='ecommerce')
-- ----------------------------
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('ecommerce:product_set', '电商-商品套图', 'ecommerce', 'ai_create', 30, 1, '商品套图一键生成7张单次消耗(按套计费)'),
('ecommerce:aplus', '电商-A+详情', 'ecommerce', 'ai_create', 20, 1, 'A+详情页图文模块生成单次消耗'),
('ecommerce:wearing', '电商-服饰穿搭', 'ecommerce', 'ai_create', 15, 1, '服饰穿搭图生成单次消耗(4张)'),
('ecommerce:replica', '电商-爆款图复刻', 'ecommerce', 'ai_create', 15, 1, '爆款图复刻生成单次消耗(4张)')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module),
                         category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- ----------------------------
-- 3. 为超级管理员角色分配4个新权限
-- ----------------------------
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'super_admin'
  AND p.code IN ('user:ecommerce:product_set', 'user:ecommerce:aplus',
                 'user:ecommerce:wearing', 'user:ecommerce:replica')
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp
                  WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- ----------------------------
-- 4. 更新 membership_benefit 4档 permission_codes
--    完整重建数组(V48最终态 + 追加电商权限),避免丢失原有权限
--    免费:   不含电商功能
--    Pro:    + 商品套图 + 爆款复刻
--    Pro+:   + 商品套图 + A+详情 + 服饰穿搭 + 爆款复刻(全部4个)
--    Ultra:  全部4个
-- ----------------------------
UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing:xiaohongshu','user:marketing:weibo',
    'user:voice:tts','user:drafts','user:content_calendar'
) WHERE level = 1;

UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing:xiaohongshu','user:marketing:weibo',
    'user:marketing:douyin','user:marketing:zhihu',
    'user:voice:tts','user:drafts','user:content_calendar',
    'user:voice:tts_design','user:video_script','user:ai_image',
    'chatbot:use','data:use','chatbot:kb','user:office_document','user:office_meeting',
    'user:ecommerce:product_set','user:ecommerce:replica'
) WHERE level = 2;

UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing:xiaohongshu','user:marketing:douyin','user:marketing:bilibili',
    'user:marketing:wechat','user:marketing:weibo','user:marketing:zhihu',
    'user:voice:tts','user:drafts','user:content_calendar',
    'user:voice:tts_design','user:video_script','user:ai_image',
    'chatbot:use','data:use','chatbot:kb','user:office_document','user:office_meeting',
    'user:voice:tts_clone','user:ai_video','user:office_ppt',
    'user:code_generator','user:code_reviewer',
    'user:translate_text','user:translate_document',
    'data:report','data:source','aiagent:use','aitoearn:use','user:voice:asr',
    'user:ecommerce:product_set','user:ecommerce:aplus',
    'user:ecommerce:wearing','user:ecommerce:replica'
) WHERE level = 3;

UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing:xiaohongshu','user:marketing:douyin','user:marketing:bilibili',
    'user:marketing:wechat','user:marketing:weibo','user:marketing:zhihu',
    'user:voice:tts','user:drafts','user:content_calendar',
    'user:voice:tts_design','user:video_script','user:ai_image',
    'chatbot:use','data:use','chatbot:kb','user:office_document','user:office_meeting',
    'user:voice:tts_clone','user:ai_video','user:office_ppt',
    'user:code_generator','user:code_reviewer',
    'user:translate_text','user:translate_document',
    'data:report','data:source','aiagent:use','aitoearn:use','user:voice:asr',
    'aitoearn:market',
    'user:ecommerce:product_set','user:ecommerce:aplus',
    'user:ecommerce:wearing','user:ecommerce:replica'
) WHERE level = 4;
