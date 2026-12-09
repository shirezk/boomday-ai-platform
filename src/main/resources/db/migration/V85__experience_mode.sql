-- V85: 体验/正式模式与体验模式每日调用限额
-- 后台配置中心「系统参数」可切换模式，并在体验模式下限制高成本功能（文本/图片/视频）的每日调用次数。
-- 幂等说明: CREATE TABLE IF NOT EXISTS + INSERT IGNORE 保证可重复执行。

CREATE TABLE IF NOT EXISTS sys_experience_usage (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL COMMENT '用户ID',
  usage_date DATE NOT NULL COMMENT '统计日期',
  category VARCHAR(16) NOT NULL COMMENT '功能类别: text/image/video',
  used_count INT NOT NULL DEFAULT 0 COMMENT '当日已调用次数',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_user_date_category (user_id, usage_date, category),
  KEY idx_experience_usage_date (usage_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='体验模式功能调用计数';

-- 默认体验模式：保留现有模拟支付体验；上线正式环境时在后台切换为 production。
INSERT IGNORE INTO sys_config (config_group, config_key, config_value, value_type, description) VALUES
('system', 'runMode', 'experience', 'string', '运行模式: experience体验 / production正式'),
('system', 'experienceTextDailyLimit', '30', 'int', '体验模式每日文本生成次数, 0为不限制'),
('system', 'experienceImageDailyLimit', '10', 'int', '体验模式每日图片生成次数, 0为不限制'),
('system', 'experienceVideoDailyLimit', '3', 'int', '体验模式每日视频生成次数, 0为不限制');
