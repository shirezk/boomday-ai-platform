-- V31: 多平台发布流
-- 一次「多平台一键发布」请求对应一条记录，聚合标题/正文/媒体URL/目标平台/定时时间

CREATE TABLE IF NOT EXISTS publish_flow (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  title VARCHAR(255) NULL COMMENT '发布标题',
  body TEXT NULL COMMENT '发布正文',
  media_urls JSON NULL COMMENT '媒体URL列表',
  platforms JSON NOT NULL COMMENT '目标平台列表JSON',
  scheduled_at DATETIME NULL COMMENT '定时发布时间(NULL为立即)',
  status VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT '状态: pending/publishing/completed/failed',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_user_id (user_id),
  KEY idx_status (status),
  KEY idx_scheduled_at (scheduled_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='发布流';
