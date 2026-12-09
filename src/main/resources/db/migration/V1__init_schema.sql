-- ============================================================
-- V1__init_schema.sql  初始化数据库 schema
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

-- ----------------------------
-- 1. 系统管理员表
-- ----------------------------
CREATE TABLE sys_admin (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    username    VARCHAR(64)  NOT NULL                COMMENT '登录用户名',
    password    VARCHAR(128) NOT NULL                COMMENT '密码(BCrypt哈希)',
    nickname    VARCHAR(64)           DEFAULT NULL   COMMENT '昵称',
    status      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态: 1启用 0禁用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_admin_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统管理员表';

-- ----------------------------
-- 2. 系统用户表
-- ----------------------------
CREATE TABLE sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    username    VARCHAR(64)  NOT NULL                COMMENT '登录用户名',
    password    VARCHAR(128) NOT NULL                COMMENT '密码(BCrypt哈希)',
    nickname    VARCHAR(64)           DEFAULT NULL   COMMENT '昵称',
    status      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态: 1启用 0禁用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统用户表';

-- ----------------------------
-- 3. 权限表
-- ----------------------------
CREATE TABLE sys_permission (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    code        VARCHAR(64)  NOT NULL                COMMENT '权限编码',
    name        VARCHAR(128) NOT NULL                COMMENT '权限名称',
    description VARCHAR(255)          DEFAULT NULL   COMMENT '权限描述',
    platform    VARCHAR(64)           DEFAULT NULL   COMMENT '所属平台',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_perm_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='权限表';

-- ----------------------------
-- 4. 用户-权限关联表
-- ----------------------------
CREATE TABLE sys_user_permission (
    id            BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id       BIGINT   NOT NULL                COMMENT '用户ID',
    permission_id BIGINT   NOT NULL                COMMENT '权限ID',
    create_time   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_perm (user_id, permission_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户-权限关联表';

-- ----------------------------
-- 5. 第三方API密钥表
-- ----------------------------
CREATE TABLE sys_api_key (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    provider    VARCHAR(64)  NOT NULL                COMMENT '供应商标识(deepseek/minimax_llm/zhipu_embedding/minimax_video/minimax_image/zhipu_video)',
    api_key     TEXT         NOT NULL                COMMENT 'API密钥(AES密文)',
    purpose     VARCHAR(255)          DEFAULT NULL   COMMENT '用途说明',
    enabled     TINYINT      NOT NULL DEFAULT 1      COMMENT '是否启用: 1启用 0禁用',
    remark      VARCHAR(255)          DEFAULT NULL   COMMENT '备注',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_api_key_provider (provider)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='第三方API密钥表';

-- ----------------------------
-- 6. 内容生成任务表
-- ----------------------------
CREATE TABLE gen_task (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id      BIGINT       NOT NULL                COMMENT '用户ID',
    platform     VARCHAR(64)  NOT NULL                COMMENT '目标平台',
    brand        VARCHAR(255)          DEFAULT NULL   COMMENT '品牌信息',
    hot_topic    TEXT                  DEFAULT NULL   COMMENT '热点话题',
    video_model  VARCHAR(64)           DEFAULT NULL   COMMENT '视频模型',
    with_image   TINYINT      NOT NULL DEFAULT 0      COMMENT '是否生成配图: 1是 0否',
    status       VARCHAR(32)  NOT NULL DEFAULT 'PENDING' COMMENT '状态: PENDING/RUNNING/SUCCESS/FAILED',
    duration_ms  BIGINT                DEFAULT NULL   COMMENT '执行耗时(毫秒)',
    error_msg    TEXT                  DEFAULT NULL   COMMENT '错误信息',
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    finish_time  DATETIME              DEFAULT NULL   COMMENT '完成时间',
    PRIMARY KEY (id),
    KEY idx_gen_task_user (user_id),
    KEY idx_gen_task_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='内容生成任务表';

-- ----------------------------
-- 7. 任务结果表
-- ----------------------------
CREATE TABLE gen_task_result (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    task_id     BIGINT       NOT NULL                COMMENT '任务ID',
    result_type VARCHAR(32)  NOT NULL                COMMENT '结果类型: text/image/video',
    content     LONGTEXT              DEFAULT NULL   COMMENT '文本内容',
    image_urls  TEXT                  DEFAULT NULL   COMMENT '图片URL列表',
    video_url   VARCHAR(512)          DEFAULT NULL   COMMENT '视频URL',
    cover_url   VARCHAR(512)          DEFAULT NULL   COMMENT '封面图URL',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_task_result_task (task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='任务结果表';

-- ----------------------------
-- 8. 案例库表
-- ----------------------------
CREATE TABLE case_library (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    platform    VARCHAR(64)  NOT NULL                COMMENT '所属平台',
    title       VARCHAR(255) NOT NULL                COMMENT '案例标题',
    content     LONGTEXT     NOT NULL                COMMENT '案例内容',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_case_library_platform (platform)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='案例库表';

-- ----------------------------
-- 9. 案例向量嵌入表
-- ----------------------------
CREATE TABLE case_embedding (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    case_id     BIGINT   NOT NULL                COMMENT '案例ID',
    embedding   LONGTEXT NOT NULL                COMMENT '向量嵌入(JSON float数组)',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_case_embedding_case (case_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='案例向量嵌入表';

-- ============================================================
-- 预置数据
-- ============================================================

-- 默认管理员 (明文密码: admin123)
INSERT INTO sys_admin (username, password, nickname, status) VALUES
('admin', '$2a$10$32e4kmHIHVau5fd3rrnp4ecm4uKV6be6JIt2FejWgG.qtImIO/xZm', '超级管理员', 1);

-- 权限项 (12条)
INSERT INTO sys_permission (code, name, description, platform) VALUES
('xiaohongshu_text',       '小红书文案',       '仅文案',     '小红书'),
('xiaohongshu_text_image', '小红书文案+图片',  '文案+封面图', '小红书'),
('douyin_script',          '抖音脚本',         '不生成视频',  '抖音'),
('douyin_video',           '抖音AI视频生成',   '含视频模型选择', '抖音'),
('bilibili_text',          'B站文案',          '',           'B站'),
('wechat_article',         '微信公众号文案',   '',           '微信公众号'),
('weibo_text',             '微博文案',         '',           '微博'),
('digital_human',          '数字人播报稿',     '',           '数字人播报稿'),
('image_prompt',           '配图提示词生成',   '',           '配图提示词生成'),
('ai_image',               'AI图片生成',       '',           'AI图片生成'),
('ai_video',               'AI视频生成',       '',           'AI视频生成'),
('other_platform',         '其他平台(知乎)',   '',           '其他平台');
