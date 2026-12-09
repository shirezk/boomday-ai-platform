-- ============================================================
-- V26__fix_voice_models.sql
-- 修正 voice_models 表：清理虚构音色，插入小米 MiMo 真实预置音色
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

-- ----------------------------
-- 1. 清理旧的虚构音色（mimo/alibaba/tencent 三家旧数据均为占位虚构 ID）
-- ----------------------------
DELETE FROM voice_models WHERE provider IN ('mimo', 'alibaba', 'tencent');

-- ----------------------------
-- 2. 插入小米 MiMo 真实预置音色
--    voice_id 对应 MiMo TTS API 的 audio.voice 字段
-- ----------------------------
INSERT INTO voice_models (name, provider, voice_id, gender, language, description, is_recommended, sort_order, enabled) VALUES
('MiMo默认',  'mimo', 'mimo_default', 'neutral', 'mixed', '默认音色（集群自动选择）',           1, 1, 1),
('冰糖',      'mimo', '冰糖',         'female',  'zh',    '清甜明亮的中文女声，适合客服与播报',     1, 2, 1),
('茉莉',      'mimo', '茉莉',         'female',  'zh',    '温柔知性的中文女声，适合情感内容',       0, 3, 1),
('苏打',      'mimo', '苏打',         'male',    'zh',    '清爽干净的中文男声，适合科技讲解',       0, 4, 1),
('白桦',      'mimo', '白桦',         'male',    'zh',    '沉稳磁性的中文男声，适合纪录片配音',     0, 5, 1),
('Mia',       'mimo', 'Mia',          'female',  'en',    '自然流畅的英文女声，适合海外内容',       0, 6, 1),
('Chloe',     'mimo', 'Chloe',        'female',  'en',    '活泼清亮的英文女声，适合短视频',         0, 7, 1),
('Milo',      'mimo', 'Milo',         'male',    'en',    '阳光年轻的英文男声，适合娱乐内容',       0, 8, 1),
('Dean',      'mimo', 'Dean',         'male',    'en',    '沉稳成熟的英文男声，适合商务内容',       0, 9, 1);
