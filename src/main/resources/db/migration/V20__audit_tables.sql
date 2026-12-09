-- ============================================================
-- V20__audit_tables.sql
-- AI 内容审核模块: 审核记录表 + 审核规则表
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

-- ----------------------------
-- 1. 审核记录表 audit_records
-- ----------------------------
CREATE TABLE IF NOT EXISTS audit_records (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id         BIGINT       NOT NULL                COMMENT '提交审核用户ID',
    audit_type     VARCHAR(16)  NOT NULL                 COMMENT '审核类型: text/image',
    input_content  LONGTEXT              DEFAULT NULL    COMMENT '审核输入文本(文本审核时)',
    input_image_url VARCHAR(500)         DEFAULT NULL    COMMENT '审核图像URL(图像审核时)',
    risk_level     VARCHAR(16)  NOT NULL                COMMENT '风险等级: pass/suspicious/violation',
    overall_score  DECIMAL(6,2)         DEFAULT 0.00    COMMENT '综合风险评分(0-100)',
    dimensions     JSON                 DEFAULT NULL    COMMENT '各维度分数: {politics,porn,violence,ad,abuse}',
    risk_words     JSON                 DEFAULT NULL    COMMENT '风险词列表',
    ocr_text       TEXT                 DEFAULT NULL    COMMENT '图像OCR提取文本',
    status         VARCHAR(20)  NOT NULL DEFAULT 'pending_review' COMMENT '状态: auto_passed/auto_violation/pending_review/review_passed/review_violated/false_alarm',
    reviewer_id    BIGINT               DEFAULT NULL    COMMENT '复核人ID',
    review_time    DATETIME             DEFAULT NULL    COMMENT '复核时间',
    review_remark  VARCHAR(500)         DEFAULT NULL    COMMENT '复核备注',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_audit_records_user (user_id),
    KEY idx_audit_records_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI内容审核记录表';

-- ----------------------------
-- 2. 审核规则表 audit_rules
-- ----------------------------
CREATE TABLE IF NOT EXISTS audit_rules (
    id                   BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    name                 VARCHAR(100) NOT NULL                COMMENT '规则名称',
    audit_type           VARCHAR(16)  NOT NULL                COMMENT '审核类型: text/image',
    dimension            VARCHAR(32)  NOT NULL                COMMENT '维度: politics/porn/violence/ad/abuse',
    threshold_pass       DECIMAL(6,2) NOT NULL DEFAULT 20.00 COMMENT '通过阈值(分数 < 该值视为通过)',
    threshold_suspicious DECIMAL(6,2) NOT NULL DEFAULT 50.00 COMMENT '可疑阈值(通过阈值 ≤ 分数 < 该值视为可疑)',
    threshold_violation  DECIMAL(6,2) NOT NULL DEFAULT 80.00 COMMENT '违规阈值(分数 ≥ 该值视为违规)',
    action               VARCHAR(20)  NOT NULL DEFAULT 'manual_review' COMMENT '处置策略: auto_pass/auto_violate/manual_review',
    enabled              TINYINT      NOT NULL DEFAULT 1      COMMENT '是否启用: 1启用 0禁用',
    create_time          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_audit_rules_type (audit_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI内容审核规则表';

-- ----------------------------
-- 3. 默认审核规则数据: 5 个维度
-- ----------------------------
INSERT INTO audit_rules (name, audit_type, dimension, threshold_pass, threshold_suspicious, threshold_violation, action, enabled) VALUES
('文本-涉政', 'text', 'politics',  10.00, 30.00, 60.00, 'auto_violate',    1),
('文本-色情', 'text', 'porn',      15.00, 40.00, 70.00, 'manual_review',   1),
('文本-暴力', 'text', 'violence',  15.00, 40.00, 70.00, 'manual_review',   1),
('文本-广告', 'text', 'ad',        20.00, 50.00, 80.00, 'auto_pass',        1),
('文本-辱骂', 'text', 'abuse',     20.00, 50.00, 80.00, 'manual_review',   1),
('图像-涉政', 'image', 'politics', 10.00, 30.00, 60.00, 'auto_violate',    1),
('图像-色情', 'image', 'porn',      15.00, 40.00, 70.00, 'auto_violate',    1),
('图像-暴力', 'image', 'violence',  15.00, 40.00, 70.00, 'manual_review',   1),
('图像-广告', 'image', 'ad',        20.00, 50.00, 80.00, 'auto_pass',        1),
('图像-辱骂', 'image', 'abuse',     20.00, 50.00, 80.00, 'manual_review',   1);
