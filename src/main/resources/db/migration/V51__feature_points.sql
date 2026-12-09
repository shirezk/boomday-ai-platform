-- V51: 功能积分配置化
-- 将各业务模块硬编码的积分消耗改为数据库配置表 sys_feature_points
-- 涵盖模块: voice/office/code/translate/chatbot
-- 幂等说明: CREATE TABLE IF NOT EXISTS 保证建表幂等;
--           INSERT ... ON DUPLICATE KEY UPDATE 配合 uk_feature_code 唯一索引保证预置数据可重跑且不重复

CREATE TABLE IF NOT EXISTS sys_feature_points (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  feature_code VARCHAR(64) NOT NULL COMMENT '功能编码(唯一)',
  feature_name VARCHAR(128) NOT NULL COMMENT '功能名称',
  module VARCHAR(32) NOT NULL COMMENT '所属模块: voice/office/code/translate/chatbot',
  points_cost INT NOT NULL DEFAULT 1 COMMENT '单次调用消耗积分',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用: 1启用 0禁用',
  remark VARCHAR(255) DEFAULT NULL COMMENT '备注',
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_feature_code (feature_code),
  KEY idx_feature_module (module)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='功能积分配置表';

-- voice 模块
INSERT INTO sys_feature_points (feature_code, feature_name, module, points_cost, enabled, remark) VALUES
('voice_tts', '语音合成', 'voice', 1, 1, NULL),
('voice_asr', '语音识别', 'voice', 1, 1, NULL)
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module);

-- office 模块
INSERT INTO sys_feature_points (feature_code, feature_name, module, points_cost, enabled, remark) VALUES
('office_summarize', '文档摘要', 'office', 1, 1, NULL),
('office_extract', '文档提取', 'office', 1, 1, NULL),
('office_rewrite', '文档改写', 'office', 1, 1, NULL),
('office_translate', '文档翻译(办公)', 'office', 1, 1, NULL),
('office_meeting_transcribe', '会议转写', 'office', 1, 1, NULL),
('office_meeting_summary', '会议纪要', 'office', 1, 1, NULL),
('office_meeting_todos', '会议待办', 'office', 1, 1, NULL),
('office_ppt', 'PPT生成', 'office', 1, 1, NULL)
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module);

-- code 模块
INSERT INTO sys_feature_points (feature_code, feature_name, module, points_cost, enabled, remark) VALUES
('code_generate', '代码生成', 'code', 1, 1, NULL),
('code_explain', '代码解释', 'code', 1, 1, NULL),
('code_optimize', '代码优化', 'code', 1, 1, NULL),
('code_comment', '代码注释', 'code', 1, 1, NULL),
('code_review', '代码审查', 'code', 1, 1, NULL)
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module);

-- translate 模块
INSERT INTO sys_feature_points (feature_code, feature_name, module, points_cost, enabled, remark) VALUES
('translate_text', '文本翻译', 'translate', 1, 1, NULL),
('translate_document', '文档翻译', 'translate', 3, 1, NULL)
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module);
