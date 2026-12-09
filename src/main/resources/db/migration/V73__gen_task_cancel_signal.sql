-- B3 任务取消传递：给 gen_task 增加取消信号列。运行中任务被取消时置 1，
-- 执行检查点检测到后将任务迁移为 CANCELLED 并清零，避免继续消耗模型额度。
ALTER TABLE gen_task
    ADD COLUMN cancel_requested TINYINT NOT NULL DEFAULT 0
    COMMENT 'B3 取消信号: 1 表示用户请求取消, 执行检查点检测到后置 CANCELLED 并清零';
