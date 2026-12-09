-- B5 工作空间成员（延续项第一批：仅成员表与写入接口，查询守卫后续分批接入）
CREATE TABLE IF NOT EXISTS workspace_member (
  id BIGINT NOT NULL AUTO_INCREMENT,
  workspace_id BIGINT NOT NULL COMMENT '工作空间ID',
  user_id BIGINT NOT NULL COMMENT '成员用户ID',
  role VARCHAR(20) NOT NULL DEFAULT 'member' COMMENT '角色: owner/admin/member',
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_workspace_member (workspace_id, user_id),
  KEY idx_workspace_member_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='B5 工作空间成员';

-- 回填：每个空间的所有者先落为 owner 成员
INSERT INTO workspace_member (workspace_id, user_id, role)
SELECT w.id, w.owner_user_id, 'owner'
FROM workspace w
WHERE NOT EXISTS (
  SELECT 1 FROM workspace_member m WHERE m.workspace_id = w.id AND m.user_id = w.owner_user_id
);
