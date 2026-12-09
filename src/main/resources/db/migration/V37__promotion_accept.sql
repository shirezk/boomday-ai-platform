-- ============================================================
-- V37__promotion_accept.sql
-- 任务市场/淘金广场 - 任务接取记录表
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

CREATE TABLE IF NOT EXISTS promotion_accept (
    id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id          BIGINT        NOT NULL                COMMENT '任务ID',
    user_id          BIGINT        NOT NULL                COMMENT '接取者用户ID',
    content_url      VARCHAR(500)          DEFAULT NULL   COMMENT '发布内容URL',
    engagement_count INT           NOT NULL DEFAULT 0      COMMENT '互动量',
    status           VARCHAR(20)   NOT NULL DEFAULT 'pending' COMMENT '状态: pending/submitted/approved/rejected/settled',
    earnings          DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '收益',
    created_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_pa_task_id (task_id),
    KEY idx_pa_user_id (user_id),
    KEY idx_pa_status (status),
    UNIQUE KEY uk_pa_task_user (task_id, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='任务接取记录';
