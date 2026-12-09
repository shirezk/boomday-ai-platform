-- A10 内容效果归因（最小切片：字段 + 事件表 + 上报接口，看板聚合后续接入）
ALTER TABLE content_metric_daily
  ADD COLUMN utm_source VARCHAR(64) NULL COMMENT 'UTM 来源',
  ADD COLUMN utm_medium VARCHAR(64) NULL COMMENT 'UTM 媒介',
  ADD COLUMN utm_campaign VARCHAR(128) NULL COMMENT 'UTM 活动',
  ADD COLUMN landing_page VARCHAR(500) NULL COMMENT '落地页',
  ADD COLUMN order_no VARCHAR(64) NULL COMMENT '关联订单号';

CREATE TABLE IF NOT EXISTS content_attribution_event (
  id BIGINT NOT NULL AUTO_INCREMENT,
  publish_record_id BIGINT NULL COMMENT '关联发布记录',
  flow_id BIGINT NULL COMMENT '关联发布流',
  user_id BIGINT NULL COMMENT '归属用户',
  workspace_id BIGINT NULL COMMENT '归属工作空间',
  platform VARCHAR(32) NULL COMMENT '平台',
  event_type VARCHAR(20) NOT NULL DEFAULT 'click' COMMENT '事件类型: click/conversion',
  utm_source VARCHAR(64) NULL,
  utm_medium VARCHAR(64) NULL,
  utm_campaign VARCHAR(128) NULL,
  landing_page VARCHAR(500) NULL,
  order_no VARCHAR(64) NULL,
  ip VARCHAR(64) NULL,
  user_agent VARCHAR(500) NULL,
  occurred_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '事件发生时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_attribution_flow_time (flow_id, occurred_at),
  KEY idx_attribution_record_time (publish_record_id, occurred_at),
  KEY idx_attribution_order (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='A10 内容归因事件';
