-- ============================================================
-- V33__agent_task_table.sql
-- AI Agent 对话流引擎 - 任务表
-- 架构借鉴 AiToEarn Agent 工作流（7 步 / 5 种消息类型）
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

CREATE TABLE IF NOT EXISTS agent_task (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT       NOT NULL                COMMENT '用户ID',
    title       VARCHAR(255)          DEFAULT NULL   COMMENT '任务标题(首条消息前30字)',
    messages    JSON                  DEFAULT NULL   COMMENT '消息列表JSON(包含所有text/step/action/error/progress消息)',
    status      VARCHAR(20)  NOT NULL DEFAULT 'pending' COMMENT '状态: pending/running/completed/failed',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_agent_user_id (user_id),
    KEY idx_agent_status (status),
    KEY idx_agent_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI Agent任务';
