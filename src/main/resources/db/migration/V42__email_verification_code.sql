-- V42: 创建邮箱验证码表，用于注册/找回密码验证码存储
-- 验证码 5 分钟有效，60 秒频率限制，一次性使用

CREATE TABLE IF NOT EXISTS email_verification_code (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  email VARCHAR(128) NOT NULL COMMENT '邮箱地址',
  code VARCHAR(8) NOT NULL COMMENT '验证码',
  purpose VARCHAR(32) NOT NULL DEFAULT 'register' COMMENT '用途: register/reset_password',
  expire_at DATETIME NOT NULL COMMENT '过期时间',
  used TINYINT NOT NULL DEFAULT 0 COMMENT '是否已使用: 1是 0否',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_email_purpose (email, purpose),
  KEY idx_expire_at (expire_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='邮箱验证码表';
