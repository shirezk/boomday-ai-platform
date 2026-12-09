-- V67: 商业化基础
-- 套餐、订阅、按日用量账单、预算、发票信息。

CREATE TABLE IF NOT EXISTS plan (
  id BIGINT NOT NULL AUTO_INCREMENT,
  code VARCHAR(32) NOT NULL COMMENT '套餐编码',
  name VARCHAR(64) NOT NULL COMMENT '套餐名称',
  monthly_price DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '月费(元)',
  included_points INT NOT NULL DEFAULT 0 COMMENT '每月包含积分',
  seat_limit INT NOT NULL DEFAULT 1 COMMENT '席位数',
  features JSON NULL COMMENT '功能列表',
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_plan_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='套餐';

INSERT INTO plan (code, name, monthly_price, included_points, seat_limit, features)
VALUES
  ('free', '免费版', 0, 100, 1, '["基础生成"]'),
  ('pro', '专业版', 99, 5000, 3, '["营销生成","多平台发布","内容效果"]'),
  ('team', '团队版', 399, 20000, 10, '["品牌资产","多人协作","用量账单"]')
ON DUPLICATE KEY UPDATE name = VALUES(name), monthly_price = VALUES(monthly_price),
  included_points = VALUES(included_points), seat_limit = VALUES(seat_limit), features = VALUES(features);

CREATE TABLE IF NOT EXISTS subscription (
  id BIGINT NOT NULL AUTO_INCREMENT,
  workspace_id BIGINT NOT NULL,
  plan_code VARCHAR(32) NOT NULL,
  seats INT NOT NULL DEFAULT 1 COMMENT '购买席位数',
  status VARCHAR(20) NOT NULL DEFAULT 'active' COMMENT 'active/expired/cancelled',
  current_period_start DATETIME NULL,
  current_period_end DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sub_workspace (workspace_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订阅';

CREATE TABLE IF NOT EXISTS usage_daily (
  id BIGINT NOT NULL AUTO_INCREMENT,
  workspace_id BIGINT NULL,
  user_id BIGINT NOT NULL,
  usage_date DATE NOT NULL,
  feature VARCHAR(64) NOT NULL COMMENT '功能/模块标识',
  calls INT NOT NULL DEFAULT 0 COMMENT '调用次数',
  points INT NOT NULL DEFAULT 0 COMMENT '消耗积分',
  cost DECIMAL(12,4) NOT NULL DEFAULT 0 COMMENT '折算成本(元)',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_usage_user_date_feature (user_id, usage_date, feature),
  KEY idx_usage_workspace_date (workspace_id, usage_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='按日用量';

CREATE TABLE IF NOT EXISTS invoice_info (
  id BIGINT NOT NULL AUTO_INCREMENT,
  workspace_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL COMMENT '发票抬头',
  tax_no VARCHAR(64) NULL COMMENT '税号',
  address VARCHAR(200) NULL,
  phone VARCHAR(50) NULL,
  bank_name VARCHAR(200) NULL,
  bank_account VARCHAR(100) NULL,
  email VARCHAR(200) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_invoice_workspace (workspace_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='发票信息';

ALTER TABLE workspace
  ADD COLUMN monthly_budget DECIMAL(12,2) NULL COMMENT '月度预算(元)',
  ADD COLUMN budget_alerted_at DATETIME NULL COMMENT '最近一次预算告警时间';
