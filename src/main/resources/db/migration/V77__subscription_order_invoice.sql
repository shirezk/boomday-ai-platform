-- B6 订阅订单与发票申请（延续项第一批：新接口独立实现，不修改既有支付回调分支）
ALTER TABLE credit_orders
  ADD COLUMN order_type VARCHAR(32) NOT NULL DEFAULT 'recharge'
      COMMENT '订单类型: recharge/membership/subscription_new/subscription_renew/subscription_seats',
  ADD COLUMN period_months INT NULL COMMENT '订阅周期(月)',
  ADD COLUMN target_plan_code VARCHAR(32) NULL COMMENT '订阅目标套餐编码',
  ADD KEY idx_order_type (order_type);

CREATE TABLE IF NOT EXISTS invoice_request (
  id BIGINT NOT NULL AUTO_INCREMENT,
  workspace_id BIGINT NOT NULL COMMENT '工作空间ID',
  user_id BIGINT NOT NULL COMMENT '申请人',
  order_id BIGINT NULL COMMENT '关联订单ID(可选)',
  title VARCHAR(200) NOT NULL COMMENT '发票抬头',
  tax_no VARCHAR(64) NULL COMMENT '税号',
  amount DECIMAL(12,2) NULL COMMENT '开票金额(元)',
  email VARCHAR(200) NULL COMMENT '接收邮箱',
  note VARCHAR(500) NULL COMMENT '备注',
  status VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT 'pending/issued/rejected',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_invoice_request_workspace (workspace_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='B6 发票申请记录';
