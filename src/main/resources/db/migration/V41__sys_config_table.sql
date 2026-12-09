-- V41: 创建通用配置表 sys_config，替代 AdminConfigCenterController 的内存 Map
-- 用于持久化 billing/membership/system 等配置项
-- 幂等说明: CREATE TABLE IF NOT EXISTS 保证建表幂等;
--           INSERT IGNORE 配合 uk_config_key 唯一索引保证预置数据可重跑且不重复

CREATE TABLE IF NOT EXISTS sys_config (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  config_group VARCHAR(32) NOT NULL COMMENT '配置分组: billing/membership/system',
  config_key VARCHAR(64) NOT NULL COMMENT '配置键',
  config_value TEXT COMMENT '配置值',
  value_type VARCHAR(16) NOT NULL DEFAULT 'string' COMMENT '值类型: string/int/boolean',
  description VARCHAR(255) COMMENT '配置说明',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用: 1是 0否',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_config_key (config_key),
  KEY idx_config_group (config_group)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='通用配置表';

-- 预置 billing 组配置
INSERT IGNORE INTO sys_config (config_group, config_key, config_value, value_type, description) VALUES
('billing', 'pointsPerYuan', '100', 'int', '1元对应的积分数量'),
('billing', 'rechargeMinPoints', '100', 'int', '单次充值最少积分数'),
('billing', 'rechargeMaxPoints', '100000', 'int', '单次充值最多积分数'),
('billing', 'freeDailyQuota', '5', 'int', '免费用户每日生成次数'),
('billing', 'consumeRatio', '1.0', 'string', '积分消耗系数'),
('billing', 'refundEnabled', 'true', 'boolean', '是否开启退款');

-- 预置 membership 组配置
INSERT IGNORE INTO sys_config (config_group, config_key, config_value, value_type, description) VALUES
('membership', 'freePoints', '0', 'int', '免费用户初始积分'),
('membership', 'proMonthlyPrice', '99', 'int', '专业版月费'),
('membership', 'proMonthlyPoints', '10000', 'int', '专业版月度积分'),
('membership', 'enterpriseMonthlyPrice', '499', 'int', '企业版月费'),
('membership', 'enterpriseMonthlyPoints', '60000', 'int', '企业版月度积分'),
('membership', 'trialDays', '7', 'int', '试用天数');

-- 预置 system 组配置
-- 注意: register.gift_points 的 config_key 带 '.' 是合法的(key 本身不参与列名解析);
--       config_group='system' 以便 AdminConfigCenterController 的 getGroup('system') 能一并返回.
INSERT IGNORE INTO sys_config (config_group, config_key, config_value, value_type, description) VALUES
('system', 'siteName', 'MarketGen AI 综合平台', 'string', '站点名称'),
('system', 'siteUrl', 'https://ai-marketing.example.com', 'string', '站点URL'),
('system', 'registerEnabled', 'true', 'boolean', '是否开放注册'),
('system', 'emailVerifyRequired', 'true', 'boolean', '注册是否需要邮箱验证'),
('system', 'register.gift_points', '100', 'int', '新用户注册赠送积分数'),
('system', 'taskMaxConcurrency', '10', 'int', '任务最大并发数'),
('system', 'taskTimeoutMs', '300000', 'int', '任务超时毫秒数'),
('system', 'auditEnabled', 'true', 'boolean', '是否开启内容审核'),
('system', 'maintenanceMode', 'false', 'boolean', '是否维护模式');
