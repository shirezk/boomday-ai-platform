-- V30: AiToEarn 平台账号表
-- 按用户维度保存已授权第三方平台账号的 OAuth 凭证

CREATE TABLE IF NOT EXISTS aitoearn_platform_account (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  platform VARCHAR(32) NOT NULL COMMENT '平台代码',
  account_name VARCHAR(128) NULL COMMENT '账号名称',
  avatar VARCHAR(500) NULL COMMENT '账号头像URL',
  access_token VARCHAR(1024) NULL COMMENT '访问令牌(AES加密)',
  refresh_token VARCHAR(1024) NULL COMMENT '刷新令牌(AES加密)',
  expires_at DATETIME NULL COMMENT '令牌过期时间',
  status VARCHAR(20) NOT NULL DEFAULT 'active' COMMENT '状态: active/expired/disabled',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_platform (user_id, platform),
  KEY idx_platform (platform)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AiToEarn平台账号';
