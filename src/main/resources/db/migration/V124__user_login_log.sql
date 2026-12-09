-- 用户登录记录，供管理端用户 360 工作台排查异常登录
CREATE TABLE IF NOT EXISTS sys_user_login_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NULL COMMENT '用户ID',
    username VARCHAR(64) NULL COMMENT '登录用户名',
    success TINYINT NOT NULL DEFAULT 1 COMMENT '1成功 0失败',
    ip VARCHAR(64) NULL COMMENT '登录IP',
    user_agent VARCHAR(500) NULL COMMENT '客户端 UA',
    message VARCHAR(255) NULL COMMENT '结果说明',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户登录记录';
