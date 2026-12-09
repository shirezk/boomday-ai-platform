-- ============================================================
-- V93__xhs_note_project.sql
-- 小红书工作台笔记项目：把每一步的输入与生成结果持久化，
-- 支持从「我的笔记项目」继续编辑，或完成后新建下一篇。
-- ============================================================

CREATE TABLE IF NOT EXISTS xhs_note_project (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '用户ID',
    title VARCHAR(255) NOT NULL DEFAULT '' COMMENT '笔记标题',
    brand VARCHAR(255) NOT NULL DEFAULT '' COMMENT '品牌',
    topic VARCHAR(500) NOT NULL DEFAULT '' COMMENT '产品/主题',
    target_user VARCHAR(255) NOT NULL DEFAULT '' COMMENT '目标用户',
    scene VARCHAR(64) NOT NULL DEFAULT '' COMMENT '内容场景',
    keyword VARCHAR(255) NOT NULL DEFAULT '' COMMENT '核心搜索词',
    body MEDIUMTEXT COMMENT '正文',
    tags_text VARCHAR(500) DEFAULT NULL COMMENT '标签(逗号分隔)',
    llm_model VARCHAR(64) DEFAULT NULL COMMENT '使用的大模型编码',
    active_step INT NOT NULL DEFAULT 0 COMMENT '当前步骤 0-4',
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/COMPLETED',
    topic_plan_json LONGTEXT COMMENT '选题简报JSON',
    cover_plan_json LONGTEXT COMMENT '封面方案JSON',
    pinned_json TEXT COMMENT '置顶评论JSON',
    cover_images_json TEXT COMMENT '封面图URL数组JSON',
    cover_style VARCHAR(64) DEFAULT NULL COMMENT '封面风格',
    cover_aspect VARCHAR(16) DEFAULT NULL COMMENT '封面比例',
    image_model VARCHAR(64) DEFAULT NULL COMMENT '生图模型',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_xhs_project_user (user_id, id),
    KEY idx_xhs_project_update (user_id, update_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='小红书笔记项目';
