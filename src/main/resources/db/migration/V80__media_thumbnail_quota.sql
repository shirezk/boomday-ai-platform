-- B4 媒体缩略图与容量配额（对象存储延续项暂不引入）
ALTER TABLE media_asset
  ADD COLUMN workspace_id BIGINT NULL COMMENT '所属工作空间',
  ADD COLUMN thumbnail_key VARCHAR(500) NULL COMMENT '缩略图对象key',
  ADD COLUMN thumbnail_url VARCHAR(1000) NULL COMMENT '缩略图访问URL',
  ADD KEY idx_media_workspace (workspace_id);

ALTER TABLE workspace
  ADD COLUMN storage_quota_alerted_at DATETIME NULL COMMENT '最近一次存储配额告警时间';
