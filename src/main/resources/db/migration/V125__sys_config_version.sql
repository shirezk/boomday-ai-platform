-- 配置中心版本快照，支持查看变更记录与回滚
CREATE TABLE IF NOT EXISTS sys_config_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    config_group VARCHAR(64) NOT NULL COMMENT '配置分组',
    snapshot TEXT NOT NULL COMMENT '分组配置快照(JSON)',
    operator VARCHAR(64) NULL COMMENT '操作人',
    change_summary VARCHAR(255) NULL COMMENT '变更说明',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_group_time (config_group, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='配置版本快照';
