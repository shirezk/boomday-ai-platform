-- V70: 内容效果指标溯源字段（A2 平台指标自动回收试点）
-- 为 content_metric_daily 增加数据来源/采集批次/同步时间，便于区分手工导入与自动回收。
ALTER TABLE content_metric_daily
  ADD COLUMN source VARCHAR(32) NOT NULL DEFAULT 'manual'
    COMMENT '数据来源: manual/aitoearn_sync' AFTER raw_json,
  ADD COLUMN sync_batch VARCHAR(64) NULL COMMENT '采集批次号' AFTER source,
  ADD COLUMN synced_at DATETIME NULL COMMENT '最近同步时间' AFTER sync_batch,
  ADD KEY idx_source (source);
