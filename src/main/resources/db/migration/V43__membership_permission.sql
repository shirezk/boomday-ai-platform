-- V43: 创建会员等级-权限映射表
-- 存储每个会员等级对应的功能权限码列表
-- 升级会员时自动授予对应权限，降级时自动回收高等级专属权限

CREATE TABLE IF NOT EXISTS membership_permission (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  membership_level TINYINT NOT NULL COMMENT '会员等级: 1=free 2=pro 3=enterprise',
  permission_code VARCHAR(64) NOT NULL COMMENT '权限码，关联 sys_permission.code',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_level_code (membership_level, permission_code),
  KEY idx_level (membership_level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='会员等级权限映射表';

-- 预置 free 等级（level=1）权限：基础 TTS 预置音色
INSERT INTO membership_permission (membership_level, permission_code) VALUES
(1, 'user:voice:tts');

-- 预置 pro 等级（level=2）权限：free + 文本设计音色
INSERT INTO membership_permission (membership_level, permission_code) VALUES
(2, 'user:voice:tts'),
(2, 'user:voice:tts_design');

-- 预置 enterprise 等级（level=3）权限：pro + 音频复刻音色
INSERT INTO membership_permission (membership_level, permission_code) VALUES
(3, 'user:voice:tts'),
(3, 'user:voice:tts_design'),
(3, 'user:voice:tts_clone');
