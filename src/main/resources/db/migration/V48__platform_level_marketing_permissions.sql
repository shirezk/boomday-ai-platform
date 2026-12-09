-- ============================================================
-- V48__platform_level_marketing_permissions.sql
-- platform-level-marketing Task 1: 平台级营销权限码改造
-- 1. 向 sys_permission 插入 6 个平台级营销权限码 (platform='用户端')
-- 2. 为超级管理员角色分配 6 个新权限码
-- 3. 更新 membership_benefit 4 档预置 permission_codes
--    移除 user:marketing 总开关, 按等级分配对应平台级权限码
--    保留 user:marketing 总开关作为向后兼容(不删除 sys_permission 中记录)
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- 幂等: 所有 INSERT 均使用 NOT EXISTS 守卫; UPDATE 天然幂等
-- 依赖: V25(sys_role_permission) V45(membership_benefit 表) V47(C 端权限码体系)
-- ============================================================

-- ----------------------------
-- 1. 新增 6 个平台级营销权限码 (platform='用户端')
--    保留原 user:marketing 作为向后兼容总开关, 不在此删除
-- ----------------------------
INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:marketing:xiaohongshu', 'AI营销-小红书', '小红书营销文案', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:marketing:xiaohongshu');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:marketing:douyin', 'AI营销-抖音', '抖音营销文案', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:marketing:douyin');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:marketing:bilibili', 'AI营销-B站', 'B站营销文案', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:marketing:bilibili');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:marketing:wechat', 'AI营销-微信公众号', '微信公众号营销文案', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:marketing:wechat');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:marketing:weibo', 'AI营销-微博', '微博营销文案', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:marketing:weibo');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:marketing:zhihu', 'AI营销-知乎', '知乎营销文案', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:marketing:zhihu');

-- ----------------------------
-- 2. 为超级管理员角色分配 6 个新平台级权限码
--    参考 V25 写法, 使用 NOT EXISTS 守卫保证幂等
-- ----------------------------
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'super_admin'
  AND p.code IN (
    'user:marketing:xiaohongshu',
    'user:marketing:douyin',
    'user:marketing:bilibili',
    'user:marketing:wechat',
    'user:marketing:weibo',
    'user:marketing:zhihu'
  )
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- ----------------------------
-- 3. 更新 membership_benefit 4 档预置 permission_codes
--    移除 user:marketing 总开关, 替换为对应平台级权限码
--    使用 UPDATE ... SET permission_codes = JSON_ARRAY(...) 重新构建完整数组
--    保留 permission_codes 中已有的其他权限码 (如 user:voice:tts / user:ai_image 等)
--
--    免费档(L1): 小红书 + 微博 (2 个平台)
--    Pro档(L2):  小红书 + 微博 + 抖音 + 知乎 (4 个平台)
--    Pro+档(L3): 全部 6 个平台
--    Ultra档(L4): 全部 6 个平台
-- ----------------------------

-- 免费档(level=1): 小红书 + 微博
UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing:xiaohongshu','user:marketing:weibo',
    'user:voice:tts','user:drafts','user:content_calendar'
) WHERE level = 1;

-- Pro档(level=2): 小红书 + 微博 + 抖音 + 知乎
UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing:xiaohongshu','user:marketing:weibo',
    'user:marketing:douyin','user:marketing:zhihu',
    'user:voice:tts','user:drafts','user:content_calendar',
    'user:voice:tts_design','user:video_script','user:ai_image','chatbot:use','data:use','chatbot:kb','user:office_document','user:office_meeting'
) WHERE level = 2;

-- Pro+档(level=3): 全部 6 个平台
UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing:xiaohongshu','user:marketing:douyin','user:marketing:bilibili',
    'user:marketing:wechat','user:marketing:weibo','user:marketing:zhihu',
    'user:voice:tts','user:drafts','user:content_calendar',
    'user:voice:tts_design','user:video_script','user:ai_image','chatbot:use','data:use','chatbot:kb','user:office_document','user:office_meeting',
    'user:voice:tts_clone','user:ai_video','user:office_ppt','user:code_generator','user:code_reviewer','user:translate_text','user:translate_document','data:report','data:source','aiagent:use','aitoearn:use','user:voice:asr'
) WHERE level = 3;

-- Ultra档(level=4): 全部 6 个平台
UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing:xiaohongshu','user:marketing:douyin','user:marketing:bilibili',
    'user:marketing:wechat','user:marketing:weibo','user:marketing:zhihu',
    'user:voice:tts','user:drafts','user:content_calendar',
    'user:voice:tts_design','user:video_script','user:ai_image','chatbot:use','data:use','chatbot:kb','user:office_document','user:office_meeting',
    'user:voice:tts_clone','user:ai_video','user:office_ppt','user:code_generator','user:code_reviewer','user:translate_text','user:translate_document','data:report','data:source','aiagent:use','aitoearn:use','user:voice:asr',
    'aitoearn:market'
) WHERE level = 4;
