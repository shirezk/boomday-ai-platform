-- V105: 下线 V3 平台级 system/user 提示词，消除“后台改了不生效”的死配置
-- 运行时实际读取路径：
--   1) V49 的 {channel}_fallback / {channel}_skill（按平台+频道选择）
--   2) PromptTemplates 中的平台兜底常量（数据库缺配时使用）
-- V3 的 *_system / *_user 在全仓库没有运行时引用，统一禁用并标注替代来源。
-- 如需恢复某个平台提示词，请改为维护对应平台的 *_fallback / *_skill 配置。
UPDATE sys_prompt
SET enabled = 0,
    remark = CONCAT('已下线：运行时不再引用，请维护 V49 频道提示词。原备注：', IFNULL(remark, ''))
WHERE code IN (
    'xhs_system', 'xhs_user',
    'douyin_system', 'douyin_user',
    'bili_system', 'bili_user',
    'wechat_system', 'wechat_user',
    'weibo_system', 'weibo_user',
    'zhihu_system', 'zhihu_user',
    'digital_human_system', 'digital_human_user',
    'image_prompt_system', 'image_prompt_user',
    'hot_analysis_system',
    'douyin_video_script_system', 'douyin_video_script_user',
    'xhs_cover_system', 'xhs_cover_default'
);
