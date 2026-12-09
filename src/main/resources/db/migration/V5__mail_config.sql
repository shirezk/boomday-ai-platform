-- V5: 邮件发送配置表，支持管理后台配置 SMTP 参数（163/Gmail 等）

CREATE TABLE sys_mail_config (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    name         VARCHAR(128) NOT NULL                COMMENT '配置名称',
    provider     VARCHAR(32)  NOT NULL                COMMENT '邮箱服务商: 163/gmail/custom',
    host         VARCHAR(255) NOT NULL                COMMENT 'SMTP主机',
    port         INT          NOT NULL                COMMENT 'SMTP端口',
    username     VARCHAR(255) NOT NULL                COMMENT '发件邮箱账号',
    password     TEXT         NOT NULL                COMMENT 'SMTP授权码(AES密文)',
    from_address VARCHAR(255)          DEFAULT NULL   COMMENT '发件人地址(空则用username)',
    use_ssl      TINYINT      NOT NULL DEFAULT 0      COMMENT '是否使用SSL: 1是 0否(用STARTTLS)',
    enabled      TINYINT      NOT NULL DEFAULT 1      COMMENT '是否启用: 1启用 0禁用',
    remark       VARCHAR(255)          DEFAULT NULL   COMMENT '备注',
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_mail_config_provider (provider)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='邮件发送配置表';

INSERT INTO sys_mail_config (name, provider, host, port, username, password, from_address, use_ssl, enabled, remark) VALUES
('163邮箱', '163', 'smtp.163.com', 465, '', '', '', 1, 0, '163邮箱SMTP,需填写授权码,SSL端口465'),
('Gmail邮箱', 'gmail', 'smtp.gmail.com', 587, '', '', '', 0, 0, 'Gmail SMTP,需填写应用专用密码,STARTTLS端口587');
