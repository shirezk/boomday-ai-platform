-- V86: 支持为指定用户取消体验模式每日调用限制（如管理员主账号）
-- 管理后台「用户管理」可将某个用户设为不限次，其他用户仍按体验模式限额执行。
ALTER TABLE sys_user ADD COLUMN experience_unlimited TINYINT NOT NULL DEFAULT 0 COMMENT '体验模式是否不限次: 0限制 1不限';
