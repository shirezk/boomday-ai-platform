-- V104: 补齐文档助手细分操作的功能积分配置
-- 前端文档助手会按 office_extract / office_rewrite / office_translate 查询开放状态与价格，
-- 但 V58 只登记了 office_summarize，导致 Ultra 用户切换“信息提取/文本改写/文本翻译”时
-- 预估计分接口返回 enabled=false，页面显示“功能未开放”，按钮被禁用。
-- 这里按摘要操作的同一价格补齐三条配置，保证四种操作都能正常使用。

INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('office_extract', '文档信息提取', 'office', 'office', 3, 1, '文档信息提取单次消耗'),
('office_rewrite', '文档文本改写', 'office', 'office', 3, 1, '文档文本改写单次消耗'),
('office_translate', '文档文本翻译', 'office', 'office', 3, 1, '文档文本翻译单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), enabled = VALUES(enabled), remark = VALUES(remark);
