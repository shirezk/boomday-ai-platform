-- V53: 支付宝支付配置表
-- 将支付宝电脑网站支付所需配置项集中存入 sys_payment_config，支持管理后台动态修改
-- 幂等说明: CREATE TABLE IF NOT EXISTS 保证建表幂等;
--           config_key 唯一索引 + INSERT ... ON DUPLICATE KEY UPDATE 保证预置数据可重跑且不重复

CREATE TABLE IF NOT EXISTS sys_payment_config (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    config_key   VARCHAR(64)  NOT NULL                COMMENT '配置键(唯一)',
    config_value TEXT                                 COMMENT '配置值',
    config_name  VARCHAR(128)          DEFAULT NULL   COMMENT '中文名',
    config_desc  VARCHAR(255)          DEFAULT NULL   COMMENT '描述',
    is_secret    TINYINT      NOT NULL DEFAULT 0      COMMENT '1=敏感字段,前端展示时脱敏',
    enabled      TINYINT      NOT NULL DEFAULT 1      COMMENT '是否启用: 1启用 0禁用',
    create_time  DATETIME              DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME              DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_config_key (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='支付配置表';

INSERT INTO sys_payment_config (config_key, config_value, config_name, config_desc, is_secret, enabled) VALUES
('alipay_enabled', '0', '是否启用支付宝', '1为启用', 0, 1),
('alipay_app_id', '', '支付宝应用ID', 'APPID', 0, 1),
('alipay_app_private_key', '', '应用私钥', 'PKCS8格式应用私钥', 1, 1),
('alipay_public_key', '', '支付宝公钥', '公钥模式下的支付宝公钥', 1, 1),
('alipay_gateway', 'https://openapi.alipay.com/gateway.do', '网关地址', '沙箱用https://openapi-sandbox.dl.alipaydev.com/gateway.do', 0, 1),
('alipay_sign_type', 'RSA2', '签名类型', 'RSA2或RSA', 0, 1),
('alipay_notify_url', 'https://your-domain.com/api/alipay/notify', '异步通知地址', '支付宝服务器回调', 0, 1),
('alipay_return_url', 'https://your-domain.com/membership/payment', '同步返回地址', '支付完跳转回前端的支付页', 0, 1)
ON DUPLICATE KEY UPDATE config_name = VALUES(config_name), config_desc = VALUES(config_desc);
