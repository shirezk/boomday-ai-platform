-- ============================================================
-- V38__content_draft.sql
-- 内容草稿箱 - 用户保存生成内容的草稿
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

CREATE TABLE IF NOT EXISTS content_draft (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id       BIGINT       NOT NULL                COMMENT '用户ID',
    title         VARCHAR(255)          DEFAULT NULL   COMMENT '草稿标题',
    content       JSON                  DEFAULT NULL   COMMENT '草稿内容(包含平台/参数/生成内容等)',
    platform      VARCHAR(32)           DEFAULT NULL   COMMENT '目标平台',
    last_edited_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后编辑时间',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_cd_user_id (user_id),
    KEY idx_cd_last_edited_at (last_edited_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='内容草稿';
