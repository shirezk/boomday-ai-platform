-- V35: 队列任务日志表
-- 记录队列中任务的执行情况，用于队列监控

CREATE TABLE IF NOT EXISTS queue_job_log (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  queue_name VARCHAR(64) NOT NULL COMMENT '队列名称',
  job_id VARCHAR(128) NULL COMMENT '任务ID',
  payload TEXT NULL COMMENT '任务载荷JSON',
  status VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT '状态: pending/running/success/failed',
  started_at DATETIME NULL COMMENT '开始时间',
  finished_at DATETIME NULL COMMENT '完成时间',
  duration_ms BIGINT NULL COMMENT '执行时长(毫秒)',
  error TEXT NULL COMMENT '错误信息',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_queue_name (queue_name),
  KEY idx_status (status),
  KEY idx_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='队列任务日志';
