-- V111: 产品埋点事件
CREATE TABLE IF NOT EXISTS user_product_event (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id    BIGINT       NOT NULL                COMMENT '所属用户ID',
    event_name VARCHAR(100) NOT NULL                COMMENT '事件名称',
    page       VARCHAR(200) NULL                    COMMENT '页面路径',
    task_id    BIGINT       NULL                    COMMENT '关联任务ID',
    properties JSON         NULL                    COMMENT '事件属性',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_product_event_name_created (event_name, created_at),
    KEY idx_product_event_user_created (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户产品埋点事件';
