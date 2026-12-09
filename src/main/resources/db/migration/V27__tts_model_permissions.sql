-- ============================================================
-- V27__tts_model_permissions.sql
-- 开放 TTS 三模型给用户选择 + RBAC 权限控制
-- 1. voice_models 增加 model_type 字段(区分预置/设计/复刻)
-- 2. 新增 3 个 用户端 平台权限项
-- 3. 为所有现有用户授予 3 项 TTS 权限(向后兼容)
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- 幂等: 所有 INSERT 均使用 NOT EXISTS 守卫
-- ============================================================

-- ----------------------------
-- 1. voice_models 增加 model_type 字段
-- ----------------------------
ALTER TABLE voice_models
    ADD COLUMN model_type VARCHAR(32) NOT NULL DEFAULT 'preset'
    COMMENT 'TTS模型类型: preset(预置音色)/voicedesign(文本设计)/voiceclone(音频复刻)'
    AFTER voice_id;

-- 现有音色均为预置音色
UPDATE voice_models SET model_type = 'preset' WHERE model_type IS NULL OR model_type = '';

-- ----------------------------
-- 2. 新增 3 个 用户端 TTS 权限项
--    platform='用户端' 确保不会混入管理后台角色管理页面
-- ----------------------------
INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:voice:tts', '语音合成-预置音色',
       '使用预置精品音色进行语音合成(mimo-v2.5-tts)', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:voice:tts');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:voice:tts_design', '语音合成-文本设计音色',
       '通过文本描述定制音色进行语音合成(mimo-v2.5-tts-voicedesign)', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:voice:tts_design');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:voice:tts_clone', '语音合成-音频复刻音色',
       '基于音频样本复刻音色进行语音合成(mimo-v2.5-tts-voiceclone)', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:voice:tts_clone');

-- ----------------------------
-- 3. 为所有现有用户授予 3 项 TTS 权限(向后兼容，管理员可随时调整)
-- ----------------------------
INSERT INTO sys_user_permission (user_id, permission_id)
SELECT u.id, p.id
FROM sys_user u
CROSS JOIN sys_permission p
WHERE p.code IN ('user:voice:tts', 'user:voice:tts_design', 'user:voice:tts_clone')
  AND u.status = 1
  AND NOT EXISTS (
      SELECT 1 FROM sys_user_permission up
      WHERE up.user_id = u.id AND up.permission_id = p.id
  );
