-- ============================================================
-- V47__expand_user_feature_permissions.sql
-- expand-entitlements-and-split-media Task 1: 扩展 C 端功能权限码体系
-- 1. 向 sys_permission 插入 C 端全功能权限码 (platform='用户端')
-- 2. 更新 membership_benefit 4 档预置 permission_codes (按等级累加)
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- 幂等: 所有 INSERT 均使用 NOT EXISTS 守卫; UPDATE 天然幂等
-- 依赖: V27(用户端TTS权限) V45(membership_benefit 表)
-- ============================================================

-- ----------------------------
-- 1. 新增 C 端全功能权限码 (platform='用户端')
--    已存在不重复插入: user:voice:tts / user:voice:tts_design /
--    user:voice:tts_clone / chatbot:use / data:use / aiagent:use / aitoearn:use
-- ----------------------------
INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:marketing', 'AI营销', 'AI内容生成(营销文案)', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:marketing');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:voice:asr', '语音识别ASR', '语音转文字(ASR)', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:voice:asr');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:video_script', '视频脚本', '视频脚本生成', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:video_script');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:ai_image', 'AI配图', 'AI配图(独立页面)', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:ai_image');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:ai_video', 'AI视频生成', 'AI视频生成(独立页面)', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:ai_video');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:office_document', '文档助手', '文档处理助手', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:office_document');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:office_meeting', '会议纪要', '会议纪要生成', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:office_meeting');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:office_ppt', 'PPT生成', 'PPT自动生成', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:office_ppt');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:code_generator', '代码生成', '代码生成助手', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:code_generator');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:code_reviewer', '代码审查', '代码审查助手', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:code_reviewer');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:translate_text', '文本翻译', '文本翻译', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:translate_text');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:translate_document', '文档翻译', '文档翻译', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:translate_document');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'chatbot:kb', '知识库', '智能客服知识库管理', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'chatbot:kb');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'data:report', '数据分析报告', '数据分析报告生成', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'data:report');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'data:source', '数据源管理', '数据源管理', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'data:source');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'aitoearn:market', '任务市场', '任务市场', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'aitoearn:market');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:drafts', '草稿箱', '内容草稿箱', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:drafts');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:content_calendar', '内容日历', '内容发布日历', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:content_calendar');

-- ----------------------------
-- 2. 更新 membership_benefit 4 档预置 permission_codes (按等级累加)
--    免费:    基础功能
--    Pro:     免费 + 设计/脚本/配图/客服/数据/知识库/文档/会议
--    Pro+:    Pro + 复刻/视频/PPT/代码/翻译/报告/数据源/Agent/任务/ASR
--    Ultra:   全部权限(含任务市场)
-- ----------------------------

-- 免费档(level=1): 基础功能
UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing','user:voice:tts','user:drafts','user:content_calendar'
) WHERE level = 1;

-- Pro档(level=2): 免费 + 更多功能
UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing','user:voice:tts','user:drafts','user:content_calendar',
    'user:voice:tts_design','user:video_script','user:ai_image','chatbot:use','data:use','chatbot:kb','user:office_document','user:office_meeting'
) WHERE level = 2;

-- Pro+档(level=3): Pro + 高级功能
UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing','user:voice:tts','user:drafts','user:content_calendar',
    'user:voice:tts_design','user:video_script','user:ai_image','chatbot:use','data:use','chatbot:kb','user:office_document','user:office_meeting',
    'user:voice:tts_clone','user:ai_video','user:office_ppt','user:code_generator','user:code_reviewer','user:translate_text','user:translate_document','data:report','data:source','aiagent:use','aitoearn:use','user:voice:asr'
) WHERE level = 3;

-- Ultra档(level=4): 全部权限(含任务市场)
UPDATE membership_benefit SET permission_codes = JSON_ARRAY(
    'user:marketing','user:voice:tts','user:drafts','user:content_calendar',
    'user:voice:tts_design','user:video_script','user:ai_image','chatbot:use','data:use','chatbot:kb','user:office_document','user:office_meeting',
    'user:voice:tts_clone','user:ai_video','user:office_ppt','user:code_generator','user:code_reviewer','user:translate_text','user:translate_document','data:report','data:source','aiagent:use','aitoearn:use','user:voice:asr',
    'aitoearn:market'
) WHERE level = 4;
