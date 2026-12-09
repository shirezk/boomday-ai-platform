-- V32: 多平台发布记录
-- 每条发布流下每个平台对应一条记录，记录该平台的发布状态与回链

CREATE TABLE IF NOT EXISTS publish_record (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  flow_id BIGINT NOT NULL COMMENT '发布流ID',
  platform VARCHAR(32) NOT NULL COMMENT '平台',
  status VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT '状态: pending/success/failed',
  post_url VARCHAR(500) NULL COMMENT '发布后的帖子URL',
  post_id VARCHAR(128) NULL COMMENT '帖子ID',
  error TEXT NULL COMMENT '错误信息',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_flow_id (flow_id),
  KEY idx_platform (platform),
  KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='发布记录';
