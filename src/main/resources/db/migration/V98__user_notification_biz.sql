-- 通知关联业务对象，支持点击通知跳转任务/订单/申诉等页面
ALTER TABLE user_notification
    ADD COLUMN biz_type VARCHAR(32) NULL COMMENT '业务类型: task/order/recharge/audit_appeal/account' AFTER type,
    ADD COLUMN biz_id BIGINT NULL COMMENT '业务对象ID' AFTER biz_type;
