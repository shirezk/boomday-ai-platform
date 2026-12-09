-- A9 用户账号安全：可选 MFA（TOTP）
ALTER TABLE sys_user
    ADD COLUMN mfa_secret VARCHAR(64) NULL COMMENT 'A9 TOTP密钥(未启用时为空)' AFTER phone,
    ADD COLUMN mfa_enabled TINYINT NOT NULL DEFAULT 0 COMMENT 'A9 是否启用MFA 0否 1是' AFTER mfa_secret;
