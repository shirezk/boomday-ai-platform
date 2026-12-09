-- A11 最佳发布时间：小时粒度指标
CREATE TABLE IF NOT EXISTS content_metric_hourly (
  id BIGINT NOT NULL AUTO_INCREMENT,
  publish_record_id BIGINT NOT NULL COMMENT '发布记录ID',
  flow_id BIGINT NULL COMMENT '发布流ID',
  workspace_id BIGINT NULL COMMENT '工作空间ID',
  metric_date DATE NOT NULL COMMENT '指标日期',
  metric_hour TINYINT NOT NULL DEFAULT 0 COMMENT '发布小时(0-23)',
  impressions BIGINT NOT NULL DEFAULT 0,
  likes BIGINT NOT NULL DEFAULT 0,
  comments BIGINT NOT NULL DEFAULT 0,
  shares BIGINT NOT NULL DEFAULT 0,
  clicks BIGINT NOT NULL DEFAULT 0,
  conversions BIGINT NOT NULL DEFAULT 0,
  spend DECIMAL(12,2) NOT NULL DEFAULT 0,
  revenue DECIMAL(12,2) NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_metric_hourly_record_date_hour (publish_record_id, metric_date, metric_hour),
  KEY idx_metric_hourly_flow (flow_id, metric_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='A11 内容效果小时指标';
