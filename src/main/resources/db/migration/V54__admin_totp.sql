-- 管理员 Google Authenticator TOTP 密钥
ALTER TABLE sys_admin ADD COLUMN totp_secret VARCHAR(64) DEFAULT NULL COMMENT 'Google Authenticator TOTP密钥(Base32)' AFTER nickname;
