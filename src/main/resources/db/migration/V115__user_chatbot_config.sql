-- V115: 客服配置云端化
-- 原先配置只存在浏览器 localStorage，换设备或团队共享时丢失；改为按用户+工作空间落库。
CREATE TABLE IF NOT EXISTS user_chatbot_config (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id      BIGINT       NOT NULL                COMMENT '用户ID',
    workspace_id BIGINT       NULL                    COMMENT '工作空间ID',
    config_json  LONGTEXT     NULL                    COMMENT '客服配置JSON',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_chatbot_config_user_ws (user_id, workspace_id),
    KEY idx_chatbot_config_workspace (workspace_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户客服配置';
