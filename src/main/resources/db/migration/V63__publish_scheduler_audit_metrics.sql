-- V63: 发布调度器、审核门禁、生成关联字段与内容效果
-- 1) publish_flow 增加执行租约/重试/审核/关联字段
-- 2) publish_record 增加 (flow_id, platform) 唯一约束与 post_id 索引
-- 3) gen_task 增加品牌/模板关联与品牌快照
-- 4) 新增 content_metric_daily 内容效果日表

ALTER TABLE publish_flow
  ADD COLUMN audit_status VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT '审核状态: pending/passed/rejected',
  ADD COLUMN audit_record_id BIGINT NULL COMMENT '文本审核记录ID',
  ADD COLUMN gen_task_id BIGINT NULL COMMENT '关联生成任务ID',
  ADD COLUMN template_id BIGINT NULL COMMENT '关联模板ID',
  ADD COLUMN brand_id BIGINT NULL COMMENT '关联品牌ID',
  ADD COLUMN remote_flow_id BIGINT NULL COMMENT 'AiToEarn 发布流ID',
  ADD COLUMN locked_by VARCHAR(64) NULL COMMENT '执行租约持有者',
  ADD COLUMN locked_until DATETIME NULL COMMENT '执行租约到期时间',
  ADD COLUMN attempt_count INT NOT NULL DEFAULT 0 COMMENT '已尝试次数',
  ADD COLUMN next_retry_at DATETIME NULL COMMENT '下次重试时间',
  ADD COLUMN last_error TEXT NULL COMMENT '最近一次错误';

ALTER TABLE publish_flow
  MODIFY COLUMN status VARCHAR(20) NOT NULL DEFAULT 'pending'
    COMMENT '状态: pending/publishing/completed/partial_success/failed';

-- 历史数据保持原有行为：新增审核门禁只对上线后的新发布生效
UPDATE publish_flow SET audit_status = 'passed' WHERE audit_status = 'pending';

ALTER TABLE publish_flow
  ADD KEY idx_due (status, audit_status, scheduled_at),
  ADD KEY idx_locked_until (locked_until),
  ADD KEY idx_gen_task_id (gen_task_id);

ALTER TABLE publish_record
  ADD KEY idx_flow_platform (flow_id, platform),
  ADD KEY idx_post_id (post_id);

-- 去重（同 flow + platform 只保留最新一条）后加唯一索引，防止重复发布记录
DELETE r1 FROM publish_record r1
  JOIN publish_record r2
    ON r1.flow_id = r2.flow_id
   AND r1.platform = r2.platform
   AND r1.id < r2.id;

ALTER TABLE publish_record
  ADD UNIQUE KEY uk_flow_platform (flow_id, platform);

ALTER TABLE gen_task
  ADD COLUMN brand_id BIGINT NULL COMMENT '关联品牌ID',
  ADD COLUMN template_id BIGINT NULL COMMENT '关联模板ID',
  ADD COLUMN brand_snapshot JSON NULL COMMENT '生成时品牌快照JSON';

CREATE TABLE IF NOT EXISTS content_metric_daily (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  publish_record_id BIGINT NOT NULL COMMENT '发布记录ID',
  flow_id BIGINT NOT NULL COMMENT '发布流ID',
  platform VARCHAR(32) NOT NULL COMMENT '平台',
  metric_date DATE NOT NULL COMMENT '指标日期',
  impressions BIGINT NOT NULL DEFAULT 0 COMMENT '曝光量',
  likes BIGINT NOT NULL DEFAULT 0 COMMENT '点赞',
  comments BIGINT NOT NULL DEFAULT 0 COMMENT '评论',
  shares BIGINT NOT NULL DEFAULT 0 COMMENT '分享',
  clicks BIGINT NOT NULL DEFAULT 0 COMMENT '点击',
  conversions BIGINT NOT NULL DEFAULT 0 COMMENT '转化',
  spend DECIMAL(14,2) NULL COMMENT '花费',
  revenue DECIMAL(14,2) NULL COMMENT '收入',
  raw_json JSON NULL COMMENT '原始数据JSON',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_record_date (publish_record_id, metric_date),
  KEY idx_metric_date (metric_date),
  KEY idx_flow_id (flow_id),
  KEY idx_platform (platform)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='内容效果日指标';
