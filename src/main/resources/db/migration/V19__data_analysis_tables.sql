-- ============================================================
-- V19__data_analysis_tables.sql
-- AI 数据分析模块(Text-to-SQL): 数据源配置 + 查询/报表
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

-- 1. 数据源配置表
CREATE TABLE IF NOT EXISTS data_sources (
    id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id           BIGINT       NOT NULL                COMMENT '所属用户ID',
    name              VARCHAR(100) NOT NULL                COMMENT '数据源名称',
    db_type           VARCHAR(20)  NOT NULL DEFAULT 'mysql' COMMENT '数据库类型: mysql/postgresql',
    host              VARCHAR(200) NOT NULL                COMMENT '主机地址',
    port              INT          NOT NULL                COMMENT '端口',
    database_name     VARCHAR(100) NOT NULL                COMMENT '数据库名',
    username          VARCHAR(100) NOT NULL                COMMENT '用户名',
    password          VARCHAR(500) NOT NULL                COMMENT '密码(AES加密存储)',
    status            VARCHAR(20)  NOT NULL DEFAULT 'active' COMMENT '状态: active/inactive',
    last_test_time    DATETIME     NULL                    COMMENT '最近测试连接时间',
    last_test_status  VARCHAR(20)  NULL                    COMMENT '最近测试结果: success/failed',
    remark            VARCHAR(500) NULL                    COMMENT '备注',
    create_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_data_sources_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI数据分析-数据源配置';

-- 2. 数据查询/报表表
CREATE TABLE IF NOT EXISTS data_queries (
    id                       BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id                  BIGINT       NOT NULL                COMMENT '所属用户ID',
    data_source_id           BIGINT       NOT NULL                COMMENT '关联数据源ID',
    name                     VARCHAR(200) NULL                    COMMENT '查询名称',
    description              VARCHAR(500) NULL                    COMMENT '查询描述',
    natural_language         TEXT         NOT NULL                COMMENT '自然语言问题',
    sql_content              TEXT         NULL                    COMMENT '生成的SQL语句',
    chart_type               VARCHAR(20)  NOT NULL DEFAULT 'table' COMMENT '图表类型: table/bar/line/pie',
    is_saved_report          TINYINT      NOT NULL DEFAULT 0      COMMENT '是否保存为报表: 0否 1是',
    refresh_interval_minutes INT          NULL                    COMMENT '刷新间隔(分钟), NULL 表示不自动刷新',
    ai_insight               TEXT         NULL                    COMMENT 'AI洞察文本',
    last_run_time            DATETIME     NULL                    COMMENT '最近执行时间',
    status                   VARCHAR(20)  NOT NULL DEFAULT 'active' COMMENT '状态: active/archived',
    create_time              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_data_queries_user (user_id),
    KEY idx_data_queries_source (data_source_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI数据分析-查询与报表';
