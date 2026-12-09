-- ============================================================
-- V11__user_membership_fields.sql
-- 扩展 sys_user 表：会员等级、积分画像、登录信息、联系方式等字段
-- 注: points 字段已在 V4 中添加,此处不重复添加
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

ALTER TABLE sys_user ADD COLUMN membership_level TINYINT NOT NULL DEFAULT 1 COMMENT '会员等级: 1免费 2专业 3企业';
ALTER TABLE sys_user ADD COLUMN membership_expire DATETIME NULL COMMENT '会员到期时间';
ALTER TABLE sys_user ADD COLUMN total_credit_consumed INT NOT NULL DEFAULT 0 COMMENT '累计消耗积分';
ALTER TABLE sys_user ADD COLUMN preferred_modules JSON NULL COMMENT '常用模块偏好';
ALTER TABLE sys_user ADD COLUMN last_module_used VARCHAR(32) NULL COMMENT '最后使用的模块';
ALTER TABLE sys_user ADD COLUMN last_login_at DATETIME NULL COMMENT '最近登录时间';
ALTER TABLE sys_user ADD COLUMN last_login_ip VARCHAR(64) NULL COMMENT '最近登录IP';
ALTER TABLE sys_user ADD COLUMN avatar VARCHAR(500) NULL COMMENT '头像URL';
ALTER TABLE sys_user ADD COLUMN phone VARCHAR(20) NULL COMMENT '手机号';

-- 复合索引：状态+会员等级(便于按会员等级筛选用户)
ALTER TABLE sys_user ADD INDEX idx_status_membership (status, membership_level);
