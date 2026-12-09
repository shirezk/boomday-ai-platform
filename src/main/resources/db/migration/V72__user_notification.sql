-- A5 用户通知中心（站内信）
CREATE TABLE IF NOT EXISTS user_notification (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL COMMENT '接收用户ID',
    type VARCHAR(32) NOT NULL DEFAULT 'system' COMMENT '通知类型: system/generate/publish/audit/budget',
    title VARCHAR(128) NOT NULL COMMENT '标题',
    content VARCHAR(1000) NOT NULL COMMENT '正文',
    is_read TINYINT NOT NULL DEFAULT 0 COMMENT '是否已读 0未读 1已读',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_user_notification_read (user_id, is_read),
    KEY idx_user_notification_created (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='A5 用户站内通知';
