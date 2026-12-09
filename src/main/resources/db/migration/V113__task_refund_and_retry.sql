-- V107: 任务退款与重跑基础
-- 1) gen_task 保存原始请求快照，支持用户一键重跑
-- 2) gen_task 记录已退回积分，保证同一任务只退一次
-- 3) 积分流水补 ref_task_id 索引，支撑按任务对账与退款查询
ALTER TABLE gen_task
    ADD COLUMN request_json LONGTEXT NULL COMMENT '原始生成请求快照，用于重跑',
    ADD COLUMN retry_of_task_id BIGINT NULL COMMENT '重跑来源任务ID',
    ADD COLUMN refunded_points INT NOT NULL DEFAULT 0 COMMENT '已退回积分',
    ADD COLUMN points_refunded_at DATETIME NULL COMMENT '积分退款时间';

ALTER TABLE sys_points_log
    ADD INDEX idx_points_log_ref_task (ref_task_id, type);
