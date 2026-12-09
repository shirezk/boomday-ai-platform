-- P1 通知偏好与多工作空间
-- 1) 用户按事件类型配置站内信/邮件开关
CREATE TABLE IF NOT EXISTS user_notification_preference (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL COMMENT '用户ID',
  event_type VARCHAR(32) NOT NULL COMMENT '事件类型: task/generate/audit/refund/publish/subscription/budget/workspace/security/system',
  in_app_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '站内信开关 1开 0关',
  email_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '邮件开关 1开 0关',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_notification_pref (user_id, event_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户通知偏好';

-- 2) 允许一人拥有多个工作空间：移除所有者唯一键，改为普通索引
ALTER TABLE workspace DROP INDEX uk_workspace_owner;
ALTER TABLE workspace ADD KEY idx_workspace_owner_status (owner_user_id, status);
