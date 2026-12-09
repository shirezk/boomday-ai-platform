-- V112: 补齐统一权限校验所需的细分功能码
-- 这些功能此前未登记在 sys_feature_points，直接调用 requireFeature 会被判定为“暂未开放”。
-- 本次以 0 积分、启用状态登记，保持原有计费行为不变，仅补齐权限与开关口径。
INSERT IGNORE INTO sys_feature_points
    (feature_code, feature_name, module, category, points_cost, enabled, remark)
VALUES
    ('code_test', '代码测试生成', 'code', 'code', 0, 1, '代码测试用例生成'),
    ('code_refactor', '代码重构', 'code', 'code', 0, 1, '代码重构建议'),
    ('prd_user_stories', '用户故事生成', 'document', 'document', 0, 1, 'PRD 用户故事生成'),
    ('video_ecommerce_script', '电商视频脚本', 'video', 'video', 0, 1, '电商商品视频脚本'),
    ('video_viral_analyze', '爆款视频分析', 'video', 'video', 0, 1, '爆款视频结构分析');
