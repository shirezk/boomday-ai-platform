-- ============================================================
-- V126__workflow_agent.sql
-- 一站式工作流生成 Agent：运行实例、步骤、产物、事件，以及管理端模板治理
-- 幂等：CREATE TABLE IF NOT EXISTS + INSERT ... ON DUPLICATE KEY UPDATE
-- ============================================================

CREATE TABLE IF NOT EXISTS workflow_run (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    run_no VARCHAR(40) NOT NULL COMMENT '运行编号',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    workflow_code VARCHAR(64) NOT NULL COMMENT '工作流编码',
    definition_json MEDIUMTEXT COMMENT '创建时的模板定义快照，保证下线/回滚不影响已创建运行',
    template_version INT NOT NULL DEFAULT 1 COMMENT '模板版本快照',
    title VARCHAR(200) NOT NULL DEFAULT '' COMMENT '运行标题',
    input_json MEDIUMTEXT COMMENT '用户输入快照JSON',
    status VARCHAR(24) NOT NULL DEFAULT 'queued' COMMENT 'queued/running/waiting_confirm/partial_success/success/failed/cancelled',
    current_step_key VARCHAR(64) DEFAULT NULL COMMENT '当前步骤',
    estimated_points INT NOT NULL DEFAULT 0 COMMENT '预估积分',
    actual_points INT NOT NULL DEFAULT 0 COMMENT '实扣积分',
    parent_task_id BIGINT DEFAULT NULL COMMENT '父任务ID',
    publish_flow_id BIGINT DEFAULT NULL COMMENT '手动发布创建的发布流ID',
    cover_artifact_id BIGINT DEFAULT NULL COMMENT '用户选择的封面产物ID',
    idempotency_key VARCHAR(64) DEFAULT NULL COMMENT '幂等键',
    cancel_requested TINYINT NOT NULL DEFAULT 0 COMMENT '是否请求取消',
    error_code VARCHAR(64) DEFAULT NULL COMMENT '错误码',
    error_msg VARCHAR(1000) DEFAULT NULL COMMENT '错误信息',
    started_at DATETIME DEFAULT NULL,
    finished_at DATETIME DEFAULT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_workflow_run_no (run_no),
    UNIQUE KEY uk_workflow_idem (user_id, idempotency_key),
    KEY idx_workflow_run_user (user_id, id),
    KEY idx_workflow_run_status (status),
    KEY idx_workflow_run_code (workflow_code, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流运行实例';

CREATE TABLE IF NOT EXISTS workflow_step_run (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    run_id BIGINT NOT NULL COMMENT '运行ID',
    step_key VARCHAR(64) NOT NULL COMMENT '步骤编码',
    step_type VARCHAR(32) NOT NULL COMMENT '步骤类型',
    name VARCHAR(128) NOT NULL COMMENT '步骤名称',
    seq INT NOT NULL DEFAULT 1 COMMENT '顺序',
    status VARCHAR(24) NOT NULL DEFAULT 'pending' COMMENT 'pending/blocked/queued/running/success/failed/skipped/cancelled',
    optional TINYINT NOT NULL DEFAULT 0 COMMENT '是否可选',
    depends_on VARCHAR(255) DEFAULT NULL COMMENT '依赖步骤，逗号分隔',
    output_json MEDIUMTEXT COMMENT '输出变量JSON',
    task_id BIGINT DEFAULT NULL COMMENT '子任务ID',
    attempts INT NOT NULL DEFAULT 0 COMMENT '已尝试次数',
    points_cost INT NOT NULL DEFAULT 0 COMMENT '实扣积分',
    error_code VARCHAR(64) DEFAULT NULL,
    error_msg VARCHAR(1000) DEFAULT NULL,
    started_at DATETIME DEFAULT NULL,
    finished_at DATETIME DEFAULT NULL,
    UNIQUE KEY uk_workflow_step (run_id, step_key),
    KEY idx_workflow_step_run (run_id, seq)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流步骤运行记录';

CREATE TABLE IF NOT EXISTS workflow_artifact (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    run_id BIGINT NOT NULL COMMENT '运行ID',
    step_id BIGINT DEFAULT NULL COMMENT '步骤ID',
    artifact_type VARCHAR(24) NOT NULL COMMENT 'text/image/video/audio/package/publish_draft',
    title VARCHAR(255) NOT NULL DEFAULT '' COMMENT '产物标题',
    content MEDIUMTEXT COMMENT '文本内容',
    url VARCHAR(1000) DEFAULT NULL COMMENT '媒体地址',
    cover_url VARCHAR(1000) DEFAULT NULL COMMENT '封面地址',
    mime_type VARCHAR(64) DEFAULT NULL COMMENT 'MIME类型',
    meta_json VARCHAR(2000) DEFAULT NULL COMMENT '扩展信息',
    status VARCHAR(24) NOT NULL DEFAULT 'ready' COMMENT 'ready/regenerating/published',
    version INT NOT NULL DEFAULT 1 COMMENT '版本号',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_workflow_artifact_run (run_id, artifact_type),
    KEY idx_workflow_artifact_step (step_id),
    KEY idx_workflow_artifact_version (run_id, step_id, artifact_type, title, version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流产物';

CREATE TABLE IF NOT EXISTS workflow_run_event (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    run_id BIGINT NOT NULL COMMENT '运行ID',
    seq INT NOT NULL COMMENT '事件序号',
    event_type VARCHAR(32) NOT NULL COMMENT '事件类型',
    payload_json MEDIUMTEXT NOT NULL COMMENT '事件数据JSON',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_workflow_event_seq (run_id, seq),
    KEY idx_workflow_event_run (run_id, id),
    KEY idx_workflow_event_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流运行事件';

-- 管理端模板治理：模板主表 + 版本表。内置模板仍由代码提供，数据库记录可按 code 覆盖。
CREATE TABLE IF NOT EXISTS workflow_agent_template (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) NOT NULL COMMENT '模板编码',
    name VARCHAR(128) NOT NULL COMMENT '模板名称',
    category VARCHAR(32) NOT NULL DEFAULT 'content' COMMENT '分类',
    goal VARCHAR(32) NOT NULL DEFAULT 'grow' COMMENT '目标',
    description VARCHAR(500) DEFAULT NULL COMMENT '一句话价值主张',
    estimated_seconds INT NOT NULL DEFAULT 120 COMMENT '参考耗时（秒）',
    status VARCHAR(16) NOT NULL DEFAULT 'draft' COMMENT 'draft/published/offline',
    published_version INT NOT NULL DEFAULT 0 COMMENT '当前发布版本号',
    gray_json VARCHAR(1000) DEFAULT NULL COMMENT '灰度规则JSON: userTail/memberLevels/channels',
    sort_weight INT NOT NULL DEFAULT 0 COMMENT '推荐排序权重',
    built_in TINYINT NOT NULL DEFAULT 0 COMMENT '是否内置模板的数据库覆盖记录',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '熔断开关，0 表示停用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_workflow_agent_template_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='一站式工作流模板';

CREATE TABLE IF NOT EXISTS workflow_agent_template_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    template_id BIGINT NOT NULL COMMENT '模板ID',
    version INT NOT NULL COMMENT '版本号',
    definition_json MEDIUMTEXT NOT NULL COMMENT '模板定义JSON',
    status VARCHAR(16) NOT NULL DEFAULT 'draft' COMMENT 'draft/published/archived',
    remark VARCHAR(500) DEFAULT NULL COMMENT '版本说明',
    created_by BIGINT DEFAULT NULL COMMENT '操作人',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_workflow_agent_version (template_id, version),
    KEY idx_workflow_agent_version_status (template_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='一站式工作流模板版本';

INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark)
VALUES ('workflow:agent', '一站式工作流', 'agent', 'agent', 0, 1, '一站式工作流生成 Agent 准入开关')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category);

INSERT IGNORE INTO sys_permission (code, name, description, platform, create_time)
VALUES ('user:workflow:agent', '一站式工作流', '一站式工作流生成 Agent', '用户端', NOW());

-- 所有启用中的会员档位默认开放一站式工作流，具体步骤仍按各自功能码计费与校验
UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:workflow:agent')
WHERE enabled = 1
  AND JSON_CONTAINS(permission_codes, '"user:workflow:agent"') = 0;

INSERT IGNORE INTO sys_permission (code, name, description, platform, create_time)
VALUES ('admin:workflow:view', '工作流模板查看', '查看一站式工作流模板与运行监控', '管理端', NOW());
INSERT IGNORE INTO sys_permission (code, name, description, platform, create_time)
VALUES ('admin:workflow:edit', '工作流模板编辑', '创建、发布、下线、回滚与灰度工作流模板', '管理端', NOW());

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code IN ('super_admin', 'operation', 'ai_trainer')
  AND p.code IN ('admin:workflow:view', 'admin:workflow:edit')
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);
