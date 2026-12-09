-- V100: 任务市场预算冻结与结算记录
-- frozen_points 表示当前仍冻结在任务中的积分，取消时退回发布方；
-- settled_points 表示已结算给接取人的累计积分，用于核对预算余额。

ALTER TABLE promotion_task
    ADD COLUMN frozen_points INT NOT NULL DEFAULT 0 COMMENT '当前冻结积分' AFTER total_budget,
    ADD COLUMN settled_points INT NOT NULL DEFAULT 0 COMMENT '已结算积分' AFTER frozen_points;

-- 历史任务没有冻结记录，保持 0，不影响新任务
