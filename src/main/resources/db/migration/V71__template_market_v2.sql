-- A6: 模板市场 2.0 — 评分防刷、变量 schema、审核记录、版本历史

-- 评分防刷：同一用户对同一模板只有一条评分记录，重复打分覆盖而非累加人数
CREATE TABLE IF NOT EXISTS market_template_rating (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  template_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  rating DECIMAL(3,2) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_template_user (template_id, user_id),
  KEY idx_rating_template (template_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 变量 schema：声明模板预填参数的必填项与类型，用于创建/更新时校验
ALTER TABLE market_templates
  ADD COLUMN variable_schema TEXT NULL COMMENT '变量schema声明(JSON)' AFTER template_config;

-- 审核记录：记录模板上下架/驳回/回滚等操作轨迹
CREATE TABLE IF NOT EXISTS market_template_audit (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  template_id BIGINT NOT NULL,
  action VARCHAR(32) NOT NULL COMMENT 'publish/reject/rollback/update',
  operator_id BIGINT NULL,
  note VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_audit_template (template_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 版本历史：每次更新留存快照，支持差异展示与回滚
CREATE TABLE IF NOT EXISTS market_template_version (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  template_id BIGINT NOT NULL,
  version INT NOT NULL,
  template_config LONGTEXT NULL,
  variable_schema TEXT NULL,
  updated_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_template_version (template_id, version),
  KEY idx_version_template (template_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
