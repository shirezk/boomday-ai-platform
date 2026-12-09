-- V68: A1 发布运营能力（取消/暂停/恢复/复制）+ 发布账号选择
-- 1) publish_record 增加 account_id，记录每条平台发布所用的授权账号
-- 2) publish_flow.status 枚举扩展 cancelled / paused（类型已为 VARCHAR(20)，仅更新注释）

ALTER TABLE publish_record
  ADD COLUMN account_id BIGINT NULL COMMENT '发布所用平台账号ID(aitoearn_platform_account.id)',
  ADD KEY idx_pr_account_id (account_id);

ALTER TABLE publish_flow
  MODIFY COLUMN status VARCHAR(20) NOT NULL DEFAULT 'pending'
    COMMENT '状态: pending/publishing/completed/partial_success/failed/cancelled/paused';
