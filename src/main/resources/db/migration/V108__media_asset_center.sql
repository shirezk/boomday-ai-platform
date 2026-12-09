-- P1 资产中心：媒体资产分类、来源任务、标签与软删除
ALTER TABLE media_asset
  ADD COLUMN asset_type VARCHAR(32) NOT NULL DEFAULT 'image' COMMENT '资产类型: image/video/audio/cover',
  ADD COLUMN source_task_id BIGINT NULL COMMENT '来源生成任务ID',
  ADD COLUMN tags VARCHAR(500) NULL COMMENT '标签，逗号分隔',
  ADD COLUMN deleted_at DATETIME NULL COMMENT '软删除时间';

ALTER TABLE media_asset
  ADD KEY idx_media_user_type (user_id, asset_type, status, created_at),
  ADD KEY idx_media_source_task (source_task_id);
