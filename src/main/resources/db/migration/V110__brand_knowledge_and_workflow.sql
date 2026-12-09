-- V110: 品牌知识库 2.0 + 用户工作流模板
-- 1) 品牌档案补充产品目录、视觉规范、语气规范、禁用声明，供生成提示词注入
-- 2) 用户可从历史任务保存可复用的工作流模板

ALTER TABLE brand_profile
    ADD COLUMN product_catalog JSON NULL COMMENT '产品目录',
    ADD COLUMN visual_spec JSON NULL COMMENT '视觉规范',
    ADD COLUMN tone_guidelines TEXT NULL COMMENT '语气规范',
    ADD COLUMN forbidden_claims JSON NULL COMMENT '禁用声明';

CREATE TABLE IF NOT EXISTS workflow_template (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id        BIGINT       NOT NULL                COMMENT '所属用户ID',
    workspace_id   BIGINT       NULL                    COMMENT '所属工作空间ID',
    name           VARCHAR(200) NOT NULL                COMMENT '工作流名称',
    description    VARCHAR(500) NULL                    COMMENT '工作流描述',
    module         VARCHAR(64)  NULL                    COMMENT '模块标识',
    task_type      VARCHAR(64)  NULL                    COMMENT '任务类型',
    platform       VARCHAR(64)  NULL                    COMMENT '目标平台',
    brand_id       BIGINT       NULL                    COMMENT '关联品牌ID',
    source_task_id BIGINT       NULL                    COMMENT '来源任务ID',
    params_json    LONGTEXT     NULL                    COMMENT '生成请求参数快照JSON',
    status         INT          NOT NULL DEFAULT 1      COMMENT '1启用 0停用',
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_workflow_template_user_status (user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户工作流模板';
