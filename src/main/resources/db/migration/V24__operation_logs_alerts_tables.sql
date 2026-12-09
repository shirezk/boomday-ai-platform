-- ============================================================
-- V24__operation_logs_alerts_tables.sql
-- 第三阶段 Task20: 操作日志表 + 系统告警表 + 敏感词表
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- 幂等: 全部使用 IF NOT EXISTS
-- ============================================================

-- ----------------------------
-- 1. 操作日志表 operation_logs
-- ----------------------------
CREATE TABLE IF NOT EXISTS operation_logs (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    admin_id        BIGINT                DEFAULT NULL   COMMENT '管理员ID',
    admin_username  VARCHAR(64)           DEFAULT NULL   COMMENT '管理员用户名',
    module          VARCHAR(32)           DEFAULT NULL   COMMENT '操作模块: user/task/finance/audit/safety/config等',
    action          VARCHAR(64)           DEFAULT NULL   COMMENT '操作动作: create/update/delete/login等',
    target_type     VARCHAR(32)           DEFAULT NULL   COMMENT '操作目标类型: user/task/role等',
    target_id       VARCHAR(64)           DEFAULT NULL   COMMENT '操作目标ID',
    detail          JSON                  DEFAULT NULL   COMMENT '操作详情(JSON)',
    ip              VARCHAR(64)           DEFAULT NULL   COMMENT '操作IP地址',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_op_logs_admin (admin_id),
    KEY idx_op_logs_module (module),
    KEY idx_op_logs_action (action),
    KEY idx_op_logs_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='管理员操作日志表';

-- ----------------------------
-- 2. 系统告警表 system_alerts
-- ----------------------------
CREATE TABLE IF NOT EXISTS system_alerts (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    type            VARCHAR(32)  NOT NULL                 COMMENT '告警类型: model_health/api_latency/queue_backlog/error_rate/threshold',
    level           VARCHAR(16)  NOT NULL DEFAULT 'info'  COMMENT '告警级别: info/warning/critical',
    title           VARCHAR(200) NOT NULL                 COMMENT '告警标题',
    content         TEXT                  DEFAULT NULL   COMMENT '告警内容',
    source          VARCHAR(64)           DEFAULT NULL   COMMENT '告警来源: monitor/scheduler/manual等',
    status          VARCHAR(20)  NOT NULL DEFAULT 'active' COMMENT '状态: active/acknowledged/resolved',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_alerts_type (type),
    KEY idx_alerts_level (level),
    KEY idx_alerts_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统告警表';

-- ----------------------------
-- 3. 敏感词表 sensitive_words (内容安全模块使用)
-- ----------------------------
CREATE TABLE IF NOT EXISTS sensitive_words (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    word            VARCHAR(100) NOT NULL                 COMMENT '敏感词',
    category        VARCHAR(32)           DEFAULT 'general' COMMENT '分类: politics/porn/violence/ad/abuse/general',
    level           VARCHAR(16)           DEFAULT 'warning' COMMENT '级别: block/warning/general',
    enabled         TINYINT      NOT NULL DEFAULT 1       COMMENT '是否启用: 1启用 0禁用',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sensitive_word (word),
    KEY idx_sensitive_category (category)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='敏感词表';

-- ----------------------------
-- 4. 插入 3 条示例告警数据 (幂等: 仅在表为空时插入)
-- ----------------------------
INSERT INTO system_alerts (type, level, title, content, source, status)
SELECT 'model_health', 'critical', '模型健康检查异常', '模型 deepseek-chat 最近一次健康检查失败,响应超时(>30000ms),已触发自动降级到备用模型。', 'scheduler', 'active'
WHERE NOT EXISTS (SELECT 1 FROM system_alerts LIMIT 1);

INSERT INTO system_alerts (type, level, title, content, source, status)
SELECT 'queue_backlog', 'warning', '任务队列积压告警', '当前待处理任务积压超过 50 个(实际 78),建议扩容 worker 或检查异常任务。', 'monitor', 'active'
WHERE NOT EXISTS (SELECT 1 FROM system_alerts WHERE type = 'queue_backlog' LIMIT 1);

INSERT INTO system_alerts (type, level, title, content, source, status)
SELECT 'api_latency', 'warning', '接口响应延迟升高', '数据查询模块平均响应时间达到 2800ms,超过阈值 2000ms,请关注。', 'monitor', 'acknowledged'
WHERE NOT EXISTS (SELECT 1 FROM system_alerts WHERE type = 'api_latency' LIMIT 1);

-- ----------------------------
-- 5. 插入若干默认敏感词 (仅在表为空时插入)
-- ----------------------------
INSERT INTO sensitive_words (word, category, level, enabled)
SELECT * FROM (
    SELECT '违禁词示例A' AS word, 'politics' AS category, 'block' AS level, 1 AS enabled
    UNION ALL SELECT '违规词示例B', 'ad', 'warning', 1
    UNION ALL SELECT '不当用语示例C', 'abuse', 'warning', 1
) t
WHERE NOT EXISTS (SELECT 1 FROM sensitive_words LIMIT 1);
