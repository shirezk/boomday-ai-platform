-- ============================================================
-- V58__add_missing_feature_points.sql
-- 补充积分系统缺失的功能编码数据
-- 为所有用户端功能页面添加对应的 feature_code 配置
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- 幂等: INSERT ... ON DUPLICATE KEY UPDATE
-- ============================================================

-- AI办公类 (category='office')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('office_summarize', '文档摘要', 'office', 'office', 3, 1, '文档摘要/提取/改写单次消耗'),
('office_meeting_summary', '会议纪要生成', 'office', 'office', 3, 1, '会议纪要生成单次消耗'),
('office_ppt', 'PPT大纲生成', 'office', 'office', 5, 1, 'PPT大纲生成单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- AI翻译类 (category='translate')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('translate_text', '文本翻译', 'translate', 'translate', 2, 1, '文本翻译单次消耗'),
('translate_document', '文档翻译', 'translate', 'translate', 5, 1, '文档翻译单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- AI语音类 (category='voice')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('voice_tts', '语音合成', 'voice', 'voice', 2, 1, '语音合成单次消耗'),
('voice_asr', '语音识别', 'voice', 'voice', 2, 1, '语音识别单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- AI代码类 (category='code')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('code_generate', '代码生成', 'code', 'code', 3, 1, '代码生成单次消耗'),
('code_review', '代码审查', 'code', 'code', 3, 1, '代码审查单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- AI数据分析类 (category='data')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('data_query', '自然语言查询', 'data', 'data', 3, 1, '自然语言查询单次消耗'),
('data_optimize', 'SQL优化', 'data', 'data', 2, 1, 'SQL优化单次消耗'),
('data_security_audit', 'SQL安全审计', 'data', 'data', 2, 1, 'SQL安全审计单次消耗'),
('db_design_generate', '数据库设计', 'data', 'data', 3, 1, '数据库设计生成单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- AI内容审核类 (category='audit')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('audit_text', '文本审核', 'audit', 'audit', 2, 1, '文本审核单次消耗'),
('audit_image', '图像审核', 'audit', 'audit', 2, 1, '图像审核单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- AI安全审计类 (category='security')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('security_audit', '安全审计', 'security', 'security', 3, 1, '安全审计单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- AI画布动画类 (category='canvas')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('canvas_animate', 'Canvas动画生成', 'canvas', 'canvas', 5, 1, 'Canvas动画生成单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- AI内容优化/提示词类 (category='content')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('content_optimize', '内容优化', 'content', 'content', 2, 1, '内容优化单次消耗'),
('image_prompt_generate', 'AI代写生图提示词', 'content', 'content', 1, 1, 'AI代写生图提示词单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- AI智能体类 (category='agent')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('ai_agent_chat', 'AI Agent对话', 'agent', 'agent', 2, 1, 'AI Agent对话单次消耗'),
('video_ad_agent', '视频广告Agent', 'agent', 'agent', 10, 1, '视频广告Agent单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- PRD/技术文档类 (category='document')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('prd_generate', 'PRD生成', 'document', 'document', 5, 1, 'PRD生成单次消耗'),
('document_generate', '技术文档生成', 'document', 'document', 5, 1, '技术文档生成单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- 视频脚本/提示词优化类 (category='video')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('video_prompt_optimize', '视频脚本优化', 'video', 'video', 3, 1, '视频脚本/提示词优化单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- 任务市场类 (category='task')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('task_breakdown', 'AI任务拆解', 'task', 'task', 3, 1, 'AI任务拆解单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);
