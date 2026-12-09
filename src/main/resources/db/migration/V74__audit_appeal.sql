-- A4 审核申诉与误杀反馈闭环
CREATE TABLE IF NOT EXISTS audit_appeal (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL COMMENT '申诉用户ID',
    audit_record_id BIGINT NULL COMMENT '关联审核记录ID',
    publish_flow_id BIGINT NULL COMMENT '关联发布流ID(可选)',
    reason VARCHAR(1000) NOT NULL COMMENT '申诉理由',
    status VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT '状态: pending/approved/rejected',
    handler_id BIGINT NULL COMMENT '处理人ID',
    handle_note VARCHAR(1000) NULL COMMENT '处理备注',
    handled_at DATETIME NULL COMMENT '处理时间',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_audit_appeal_user (user_id),
    KEY idx_audit_appeal_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='A4 审核申诉单';
