-- V44: 创建会员等级-模型类型映射表
-- 按会员等级限制用户可用的模型类型
-- free: text + asr + embedding (基础文本/语音识别/向量)
-- pro: + image + voice_design (图片生成/文本设计音色)
-- enterprise: + tts + voice_clone + video (预置音色/音频复刻/视频生成)

CREATE TABLE IF NOT EXISTS membership_model_type (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  membership_level TINYINT NOT NULL COMMENT '会员等级: 1=free 2=pro 3=enterprise',
  model_type VARCHAR(32) NOT NULL COMMENT '模型类型: text/asr/tts/voice_clone/voice_design/image/video/embedding',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_level_type (membership_level, model_type),
  KEY idx_level (membership_level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员等级模型类型映射表';

-- 预置 free 等级（level=1）模型类型
INSERT IGNORE INTO membership_model_type (membership_level, model_type) VALUES
(1, 'text'),
(1, 'asr'),
(1, 'embedding');

-- 预置 pro 等级（level=2）模型类型（包含 free 的，累加）
INSERT IGNORE INTO membership_model_type (membership_level, model_type) VALUES
(2, 'text'),
(2, 'asr'),
(2, 'embedding'),
(2, 'image'),
(2, 'voice_design');

-- 预置 enterprise 等级（level=3）模型类型（全部 8 种）
INSERT IGNORE INTO membership_model_type (membership_level, model_type) VALUES
(3, 'text'),
(3, 'asr'),
(3, 'tts'),
(3, 'voice_clone'),
(3, 'voice_design'),
(3, 'image'),
(3, 'video'),
(3, 'embedding');
