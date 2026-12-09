-- V102: 会员权益与真实功能权限对齐
-- 会员升级页的权益对比直接读取 membership_benefit.permission_codes。
-- V45 预置数据只覆盖少量权限码，且 level 3 与 level 4 完全相同，导致
-- Ultra/Pro+ 在页面上几乎全部显示“—”。这里按会员档位补齐功能权限。

-- 专业版（level 2）：内容营销、基础创作、文档与翻译、基础客服与语音
UPDATE membership_benefit
SET permission_codes = JSON_ARRAY(
        'user:marketing:xiaohongshu', 'user:marketing:douyin', 'user:marketing:bilibili',
        'user:marketing:wechat', 'user:marketing:weibo', 'user:marketing:zhihu',
        'user:video_script', 'user:ai_image',
        'user:ecommerce:product_set', 'user:ecommerce:white_bg', 'user:ecommerce:change_bg',
        'user:office_document', 'user:translate_text',
        'user:voice:tts', 'user:voice:tts_design',
        'chatbot:use', 'chatbot:kb',
        'data:use', 'user:drafts', 'user:content_calendar'
    )
WHERE level = 2;

-- 高级版（level 3）：在专业版基础上增加视频、完整电商视觉、办公研发与数据能力
UPDATE membership_benefit
SET permission_codes = JSON_ARRAY(
        'user:marketing', 'user:marketing:xiaohongshu', 'user:marketing:douyin',
        'user:marketing:bilibili', 'user:marketing:wechat', 'user:marketing:weibo',
        'user:marketing:zhihu',
        'user:video_script', 'user:ai_image', 'user:ai_video',
        'user:ecommerce:product_set', 'user:ecommerce:white_bg', 'user:ecommerce:change_bg',
        'user:ecommerce:aplus', 'user:ecommerce:wearing', 'user:ecommerce:replica',
        'user:ecommerce:detail_page', 'user:ecommerce:multi_view',
        'user:office_document', 'user:office_meeting', 'user:office_ppt',
        'user:code_generator', 'user:code_reviewer',
        'user:translate_text', 'user:translate_document',
        'user:voice:tts', 'user:voice:tts_design', 'user:voice:tts_clone', 'user:voice:asr',
        'chatbot:use', 'chatbot:kb', 'aiagent:use',
        'data:use', 'data:report', 'data:source',
        'user:drafts', 'user:content_calendar',
        'aitoearn:use', 'aitoearn:market'
    )
WHERE level = 3;

-- 旗舰版（level 4）：高级版全部能力 + 审核、安全审计与 Canvas 动画
UPDATE membership_benefit
SET permission_codes = JSON_ARRAY(
        'user:marketing', 'user:marketing:xiaohongshu', 'user:marketing:douyin',
        'user:marketing:bilibili', 'user:marketing:wechat', 'user:marketing:weibo',
        'user:marketing:zhihu',
        'user:video_script', 'user:ai_image', 'user:ai_video',
        'user:ecommerce:product_set', 'user:ecommerce:white_bg', 'user:ecommerce:change_bg',
        'user:ecommerce:aplus', 'user:ecommerce:wearing', 'user:ecommerce:replica',
        'user:ecommerce:detail_page', 'user:ecommerce:multi_view',
        'user:office_document', 'user:office_meeting', 'user:office_ppt',
        'user:code_generator', 'user:code_reviewer',
        'user:translate_text', 'user:translate_document',
        'user:voice:tts', 'user:voice:tts_design', 'user:voice:tts_clone', 'user:voice:asr',
        'chatbot:use', 'chatbot:kb', 'aiagent:use',
        'data:use', 'data:report', 'data:source',
        'user:drafts', 'user:content_calendar',
        'aitoearn:use', 'aitoearn:market',
        'user:audit_text', 'user:audit_image',
        'user:security_audit', 'user:canvas_animate'
    )
WHERE level = 4;
