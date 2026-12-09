-- ============================================================
-- V16__chatbot_tables.sql
-- 智能客服相关表：知识库文档、知识库分段、会话、消息
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

-- ----------------------------
-- 1. 知识库文档表
-- ----------------------------
CREATE TABLE IF NOT EXISTS kb_documents (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id       BIGINT       NOT NULL                COMMENT '上传用户ID',
    title         VARCHAR(255) NOT NULL                COMMENT '文档标题',
    doc_type      VARCHAR(32)  NOT NULL                COMMENT '文档类型: pdf/word/txt/markdown/excel/webpage/manual',
    file_url      VARCHAR(500)          DEFAULT NULL   COMMENT '文件存储URL',
    file_size     BIGINT                DEFAULT NULL   COMMENT '文件大小(字节)',
    content_text  LONGTEXT              DEFAULT NULL   COMMENT '提取的纯文本内容',
    source_url    VARCHAR(500)          DEFAULT NULL   COMMENT '来源URL(网页类型)',
    index_status  TINYINT      NOT NULL DEFAULT 1      COMMENT '索引状态: 1待处理 2处理中 3已索引 4失败',
    index_error   TEXT                  DEFAULT NULL   COMMENT '索引失败原因',
    indexed_at    DATETIME              DEFAULT NULL   COMMENT '索引完成时间',
    segment_count INT          NOT NULL DEFAULT 0      COMMENT '分段数量',
    audit_status  TINYINT      NOT NULL DEFAULT 1      COMMENT '审核状态: 1待审核 2已通过 3已拒绝',
    audited_at    DATETIME              DEFAULT NULL   COMMENT '审核时间',
    audited_by    BIGINT                DEFAULT NULL   COMMENT '审核人ID',
    status        TINYINT      NOT NULL DEFAULT 1      COMMENT '状态: 1启用 2禁用',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_user_id (user_id),
    KEY idx_index_status (index_status),
    KEY idx_audit_status (audit_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识库文档表';

-- ----------------------------
-- 2. 知识库分段表
-- ----------------------------
CREATE TABLE IF NOT EXISTS kb_segments (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    doc_id           BIGINT       NOT NULL                COMMENT '所属文档ID',
    segment_index    INT          NOT NULL                COMMENT '分段序号(从0开始)',
    content          TEXT         NOT NULL                COMMENT '分段文本内容',
    char_count       INT          NOT NULL DEFAULT 0      COMMENT '字符数',
    vector_embedding JSON                  DEFAULT NULL   COMMENT '向量嵌入',
    vector_id        VARCHAR(128)          DEFAULT NULL   COMMENT '向量库ID',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_doc_id (doc_id),
    KEY idx_vector_id (vector_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识库分段表';

-- ----------------------------
-- 3. 客服会话表
-- ----------------------------
CREATE TABLE IF NOT EXISTS chat_sessions (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id            BIGINT       NOT NULL                COMMENT '用户ID',
    title              VARCHAR(255)          DEFAULT NULL   COMMENT '会话标题',
    status             TINYINT      NOT NULL DEFAULT 1      COMMENT '状态: 1进行中 2已结束 3已转人工',
    source             VARCHAR(32)  NOT NULL DEFAULT 'web'  COMMENT '来源渠道: web/app/api',
    source_page         VARCHAR(255)          DEFAULT NULL   COMMENT '来源页面',
    satisfaction       TINYINT               DEFAULT NULL   COMMENT '满意度评分(1-5星)',
    is_helpful         TINYINT               DEFAULT NULL   COMMENT '是否有帮助: 0否 1是',
    transferred_at     DATETIME              DEFAULT NULL   COMMENT '转人工时间',
    transfer_reason    VARCHAR(255)          DEFAULT NULL   COMMENT '转人工原因',
    agent_id           BIGINT                DEFAULT NULL   COMMENT '接待客服ID',
    message_count      INT          NOT NULL DEFAULT 0      COMMENT '消息总数',
    user_message_count INT          NOT NULL DEFAULT 0      COMMENT '用户消息数',
    ai_message_count   INT          NOT NULL DEFAULT 0      COMMENT 'AI消息数',
    ended_at           DATETIME              DEFAULT NULL   COMMENT '会话结束时间',
    create_time        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_user_id_created (user_id, create_time),
    KEY idx_status (status),
    KEY idx_created_at (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='客服会话表';

-- ----------------------------
-- 4. 客服消息表
-- ----------------------------
CREATE TABLE IF NOT EXISTS chat_messages (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    session_id      BIGINT       NOT NULL                COMMENT '会话ID',
    role            VARCHAR(16)  NOT NULL                COMMENT '角色: user/assistant/system',
    content         TEXT         NOT NULL                COMMENT '消息内容',
    content_type    VARCHAR(32)  NOT NULL DEFAULT 'text' COMMENT '内容类型: text/markdown/image/card',
    rag_sources     JSON                  DEFAULT NULL   COMMENT 'RAG检索来源(文档分段ID列表)',
    model_id        BIGINT                DEFAULT NULL   COMMENT '使用的模型ID',
    prompt_version  INT                   DEFAULT NULL   COMMENT '提示词版本号',
    user_feedback   TINYINT               DEFAULT NULL   COMMENT '用户反馈: 1点赞 2点踩',
    feedback_reason VARCHAR(255)          DEFAULT NULL   COMMENT '反馈原因',
    credit_cost     INT          NOT NULL DEFAULT 0      COMMENT '消耗积分',
    token_usage     JSON                  DEFAULT NULL   COMMENT 'Token用量: {prompt:0,completion:0,total:0}',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_session_id (session_id),
    KEY idx_created_at (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='客服消息表';
