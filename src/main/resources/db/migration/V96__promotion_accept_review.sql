-- 任务市场接取记录补充审核与结算字段
ALTER TABLE promotion_accept
    ADD COLUMN reject_reason VARCHAR(500) NULL COMMENT '驳回原因' AFTER earnings,
    ADD COLUMN settled_at DATETIME NULL COMMENT '结算时间' AFTER reject_reason;
