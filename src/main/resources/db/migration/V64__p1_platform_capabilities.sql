-- V64: P1 平台能力
-- 品牌资产 / A-B 实验 / 模型调用日志 / 调度器锁 / 任务可靠性 / RAG 索引治理 / 媒体资产

-- ===== 品牌资产 =====
CREATE TABLE IF NOT EXISTS brand_profile (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL COMMENT '所属用户',
  name VARCHAR(100) NOT NULL COMMENT '品牌名称',
  industry VARCHAR(100) NULL COMMENT '行业',
  audience VARCHAR(500) NULL COMMENT '目标受众',
  tone VARCHAR(500) NULL COMMENT '语气风格',
  banned_words JSON NULL COMMENT '禁用词',
  logo_url VARCHAR(500) NULL COMMENT 'Logo地址',
  palette JSON NULL COMMENT '色板',
  fonts JSON NULL COMMENT '字体',
  cases TEXT NULL COMMENT '优秀案例',
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_brand_user (user_id),
  KEY idx_brand_name (user_id, name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='品牌档案';

CREATE TABLE IF NOT EXISTS brand_asset (
  id BIGINT NOT NULL AUTO_INCREMENT,
  brand_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  asset_type VARCHAR(32) NOT NULL COMMENT 'logo/image/font/color/doc',
  name VARCHAR(200) NULL,
  url VARCHAR(500) NOT NULL,
  metadata JSON NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_asset_brand (brand_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='品牌素材';

-- ===== Prompt A/B 实验 =====
CREATE TABLE IF NOT EXISTS prompt_experiment (
  id BIGINT NOT NULL AUTO_INCREMENT,
  prompt_code VARCHAR(100) NOT NULL COMMENT '提示词编码',
  name VARCHAR(200) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'running' COMMENT 'draft/running/stopped',
  description VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_exp_code_status (prompt_code, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='提示词实验';

CREATE TABLE IF NOT EXISTS prompt_variant (
  id BIGINT NOT NULL AUTO_INCREMENT,
  experiment_id BIGINT NOT NULL,
  variant_key VARCHAR(20) NOT NULL COMMENT '如 A/B/C',
  content MEDIUMTEXT NOT NULL COMMENT '变体提示词内容',
  weight INT NOT NULL DEFAULT 50 COMMENT '权重',
  is_control TINYINT NOT NULL DEFAULT 0 COMMENT '是否对照组',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_exp_variant (experiment_id, variant_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实验变体';

CREATE TABLE IF NOT EXISTS prompt_exposure (
  id BIGINT NOT NULL AUTO_INCREMENT,
  experiment_id BIGINT NOT NULL,
  variant_id BIGINT NOT NULL,
  prompt_code VARCHAR(100) NOT NULL,
  user_id BIGINT NULL,
  gen_task_id BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_exposure_exp (experiment_id, created_at),
  KEY idx_exposure_user (user_id, prompt_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实验曝光记录';

-- ===== 模型调用日志 =====
CREATE TABLE IF NOT EXISTS llm_call_log (
  id BIGINT NOT NULL AUTO_INCREMENT,
  model_code VARCHAR(100) NULL,
  provider VARCHAR(50) NULL,
  model_name VARCHAR(100) NULL,
  scene VARCHAR(100) NULL,
  success TINYINT NOT NULL DEFAULT 1,
  elapsed_ms BIGINT NULL,
  error_msg VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_llm_log_time (created_at),
  KEY idx_llm_log_model (model_code, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模型调用日志';

-- ===== 调度器分布式锁 =====
CREATE TABLE IF NOT EXISTS scheduler_lock (
  name VARCHAR(100) NOT NULL,
  locked_by VARCHAR(100) NULL,
  locked_until DATETIME NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='调度器锁';

-- ===== 任务可靠性 =====
ALTER TABLE gen_task
  ADD COLUMN locked_by VARCHAR(64) NULL COMMENT '执行租约持有者',
  ADD COLUMN locked_until DATETIME NULL COMMENT '执行租约到期时间',
  ADD COLUMN attempt_count INT NOT NULL DEFAULT 0 COMMENT '已尝试次数',
  ADD COLUMN next_retry_at DATETIME NULL COMMENT '下次重试时间',
  ADD COLUMN last_error TEXT NULL COMMENT '最近一次错误',
  ADD KEY idx_task_due (status, next_retry_at),
  ADD KEY idx_task_lease (status, locked_until);

-- ===== Agent SSE 会话状态（重启后可恢复/清理） =====
CREATE TABLE IF NOT EXISTS agent_sse_session (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  session_key VARCHAR(64) NOT NULL,
  task_id BIGINT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'active' COMMENT 'active/closed/expired',
  last_active_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sse_session_key (session_key),
  KEY idx_sse_user (user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent SSE 会话状态';

-- ===== RAG 索引治理 =====
ALTER TABLE kb_documents
  ADD COLUMN doc_version INT NOT NULL DEFAULT 1 COMMENT '文档版本';

ALTER TABLE kb_segments
  ADD COLUMN chunk_index INT NULL COMMENT '分段序号(与 segment_index 同步)';

ALTER TABLE kb_segments
  ADD FULLTEXT INDEX ft_kb_segments_content (content) WITH PARSER ngram;

-- ===== 媒体资产 =====
CREATE TABLE IF NOT EXISTS media_asset (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NULL,
  storage_type VARCHAR(20) NOT NULL DEFAULT 'local' COMMENT 'local/s3/minio',
  object_key VARCHAR(500) NOT NULL COMMENT '存储对象key',
  original_name VARCHAR(255) NULL,
  content_type VARCHAR(100) NULL,
  size_bytes BIGINT NULL,
  url VARCHAR(500) NULL COMMENT '访问URL',
  expires_at DATETIME NULL COMMENT '过期时间(为空表示长期保留)',
  status VARCHAR(20) NOT NULL DEFAULT 'active' COMMENT 'active/deleted',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_media_key (object_key),
  KEY idx_media_expire (status, expires_at),
  KEY idx_media_user (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='媒体资产';
