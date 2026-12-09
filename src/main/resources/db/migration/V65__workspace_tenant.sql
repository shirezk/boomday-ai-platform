-- V65: 工作空间（多租户基础）
-- 说明：先落地 workspace 与核心表的 workspace_id，历史数据按归属用户回填默认空间；
-- 查询强制过滤在 Service 层逐步接入，避免一次性改动全部既有查询。

CREATE TABLE IF NOT EXISTS workspace (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL COMMENT '空间名称',
  owner_user_id BIGINT NOT NULL COMMENT '所属用户',
  plan VARCHAR(32) NOT NULL DEFAULT 'free' COMMENT '套餐编码',
  seat_limit INT NOT NULL DEFAULT 1 COMMENT '席位数上限',
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_workspace_owner (owner_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作空间';

-- 为已有用户创建默认空间
INSERT INTO workspace (name, owner_user_id, plan, seat_limit)
SELECT CONCAT('默认空间-', u.id), u.id, 'free', 1
FROM sys_user u
WHERE NOT EXISTS (SELECT 1 FROM workspace w WHERE w.owner_user_id = u.id);

ALTER TABLE gen_task
  ADD COLUMN workspace_id BIGINT NULL COMMENT '所属工作空间',
  ADD KEY idx_gen_task_workspace (workspace_id);

ALTER TABLE publish_flow
  ADD COLUMN workspace_id BIGINT NULL COMMENT '所属工作空间',
  ADD KEY idx_publish_flow_workspace (workspace_id);

ALTER TABLE content_metric_daily
  ADD COLUMN workspace_id BIGINT NULL COMMENT '所属工作空间',
  ADD KEY idx_metric_workspace (workspace_id);

ALTER TABLE credit_orders
  ADD COLUMN workspace_id BIGINT NULL COMMENT '所属工作空间',
  ADD COLUMN seat_count INT NULL COMMENT '购买席位数',
  ADD KEY idx_order_workspace (workspace_id);

-- 回填历史数据的默认空间
UPDATE gen_task t
JOIN workspace w ON w.owner_user_id = t.user_id
SET t.workspace_id = w.id
WHERE t.workspace_id IS NULL;

UPDATE publish_flow f
JOIN workspace w ON w.owner_user_id = f.user_id
SET f.workspace_id = w.id
WHERE f.workspace_id IS NULL;

UPDATE content_metric_daily m
JOIN publish_record r ON r.id = m.publish_record_id
JOIN publish_flow f ON f.id = r.flow_id
JOIN workspace w ON w.owner_user_id = f.user_id
SET m.workspace_id = w.id
WHERE m.workspace_id IS NULL;

UPDATE credit_orders o
JOIN workspace w ON w.owner_user_id = o.user_id
SET o.workspace_id = w.id
WHERE o.workspace_id IS NULL;
