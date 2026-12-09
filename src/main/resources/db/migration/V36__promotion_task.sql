-- ============================================================
-- V36__promotion_task.sql
-- 任务市场/淘金广场 - 推广任务表
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

CREATE TABLE IF NOT EXISTS promotion_task (
    id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    title           VARCHAR(255)  NOT NULL                COMMENT '任务标题',
    description     TEXT                   DEFAULT NULL   COMMENT '任务描述',
    platform        VARCHAR(32)   NOT NULL                COMMENT '目标平台',
    settlement_type VARCHAR(10)   NOT NULL                COMMENT '结算类型: CPS/CPE/CPM',
    price_per_unit  DECIMAL(10,2) NOT NULL                COMMENT '单价',
    total_budget    DECIMAL(12,2) NOT NULL                COMMENT '总预算',
    max_per_user    INT           NOT NULL DEFAULT 1      COMMENT '每人限接数',
    fan_limit_min   INT                    DEFAULT NULL   COMMENT '粉丝数下限',
    fan_limit_max   INT                    DEFAULT NULL   COMMENT '粉丝数上限',
    deadline        DATETIME      NOT NULL                COMMENT '截止日期',
    status          VARCHAR(20)   NOT NULL DEFAULT 'open' COMMENT '状态: open/in_progress/completed/cancelled',
    creator_id      BIGINT        NOT NULL                COMMENT '创建者用户ID',
    accepted_count  INT           NOT NULL DEFAULT 0      COMMENT '已接取数',
    total_slots     INT           NOT NULL                COMMENT '总名额',
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_pt_status (status),
    KEY idx_pt_creator_id (creator_id),
    KEY idx_pt_platform (platform),
    KEY idx_pt_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='推广任务';
