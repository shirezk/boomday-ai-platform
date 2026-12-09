INSERT INTO sys_feature_points (feature_code, feature_name, module, points_cost, enabled, remark)
SELECT 'chatbot_chat', '智能对话', 'chatbot', 1, 1, '智能客服对话单次消耗'
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_feature_points WHERE feature_code = 'chatbot_chat'
);
