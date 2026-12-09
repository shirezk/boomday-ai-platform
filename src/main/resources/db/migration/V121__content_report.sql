-- V121: 内容举报持久化
-- 管理端内容安全页此前使用内存 Map 存放举报，重启即丢失；改为数据库存储，
-- 并记录处理人、处理备注与处理时间，便于审计追溯。

CREATE TABLE IF NOT EXISTS content_report (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  report_type VARCHAR(32) NOT NULL DEFAULT 'content' COMMENT '举报类型: content/image/video',
  target_type VARCHAR(32) NOT NULL COMMENT '目标类型: task/case/comment 等',
  target_id VARCHAR(64) NOT NULL COMMENT '目标ID',
  reporter VARCHAR(64) NULL COMMENT '举报人展示名',
  reporter_id BIGINT NULL COMMENT '举报人用户ID',
  reason VARCHAR(500) NOT NULL COMMENT '举报原因',
  status VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT '状态: pending/resolved/rejected',
  handler_id BIGINT NULL COMMENT '处理人ID',
  handler_name VARCHAR(64) NULL COMMENT '处理人名称',
  handle_remark VARCHAR(500) NULL COMMENT '处理备注',
  handled_at DATETIME NULL COMMENT '处理时间',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_status (status),
  KEY idx_target (target_type, target_id),
  KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='内容举报记录';
