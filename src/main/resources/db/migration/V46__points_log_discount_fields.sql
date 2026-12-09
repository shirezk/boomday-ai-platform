-- V46: 扩展 sys_points_log 表记录折扣信息
-- 用于会员积分消耗折扣审计：原价 / 折扣系数 / 实扣金额

ALTER TABLE sys_points_log ADD COLUMN original_amount INT NULL COMMENT '原始消耗金额(折扣前)' AFTER change_amount;
ALTER TABLE sys_points_log ADD COLUMN discount DECIMAL(4,2) NULL COMMENT '折扣系数(1.0=原价 0.8=8折)' AFTER original_amount;
