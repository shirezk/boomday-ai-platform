-- V66: 模板市场供给侧
-- 模板创作者与版本治理；效果榜单基于 publish_flow.template_id + content_metric_daily 聚合。

ALTER TABLE market_templates
  ADD COLUMN creator_id BIGINT NULL COMMENT '创作者用户ID',
  ADD COLUMN version INT NOT NULL DEFAULT 1 COMMENT '模板版本号',
  ADD KEY idx_template_creator (creator_id);
