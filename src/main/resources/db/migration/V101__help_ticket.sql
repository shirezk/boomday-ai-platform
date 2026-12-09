-- V101: 帮助中心工单，支持用户提交问题并追踪处理状态

CREATE TABLE IF NOT EXISTS help_ticket (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT       NOT NULL COMMENT '提交用户ID',
    title       VARCHAR(100) NOT NULL COMMENT '问题标题',
    description VARCHAR(2000) NOT NULL COMMENT '问题描述',
    contact     VARCHAR(100) DEFAULT NULL COMMENT '联系方式',
    status      VARCHAR(20)  NOT NULL DEFAULT 'pending' COMMENT '状态: pending/processing/resolved',
    reply       VARCHAR(2000) DEFAULT NULL COMMENT '处理回复',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_help_ticket_user (user_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '帮助中心工单';
