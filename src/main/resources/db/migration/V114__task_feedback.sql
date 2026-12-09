-- V114: 结构化结果反馈
-- 统一承接“有用/无用/有错误”及错误归因，替代把反馈写入 gen_task.error_msg 的临时方案。
CREATE TABLE IF NOT EXISTS task_feedback (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id    BIGINT       NOT NULL                COMMENT '反馈用户ID',
    task_id    BIGINT       NOT NULL                COMMENT '关联任务ID',
    rating     VARCHAR(20)  NOT NULL                COMMENT 'useful/useless/error',
    reason     VARCHAR(64)  NULL                    COMMENT '错误类型: fact/compliance/format/duplicate/other',
    detail     VARCHAR(1000) NULL                   COMMENT '补充说明',
    model      VARCHAR(64)  NULL                    COMMENT '生成模型',
    prompt_version VARCHAR(64) NULL                 COMMENT '提示词版本',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_task_feedback_user_task (user_id, task_id),
    KEY idx_task_feedback_rating (rating, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='任务结果反馈';
