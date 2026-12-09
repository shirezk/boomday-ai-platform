-- ============================================================
-- V118__rebalance_membership_benefits.sql
-- 会员权益全量重配：按「免费 → Pro → Pro+ → Ultra」逐档累加重建
--
-- 背景：
--   历史迁移多次追加/重建 membership_benefit.permission_codes，
--   V102 只重建了 level 2/3/4，导致付费档丢失 V91 追加的 5 个小红书权限
--   与 V95 追加的 4 个公众号权限，且各档之间差异不完整。
--
-- 设计原则：
--   1. 四档严格累加，高等级包含低等级全部权益，避免升级后能力倒退；
--   2. 按「基础创作 → 多平台/办公 → 视频/研发/自动化 → 安全审核」分档，
--      与积分体系（视频最高、图片中等、文本最低）的成本结构匹配；
--   3. 权益码全部为 sys_permission 中已登记的权限码，不新增未定义编码；
--   4. UPDATE 完整重建数组，天然幂等，可重复执行。
--
-- 分档说明：
--   免费版：小红书/微博文案、AI 配图、视频脚本、文本翻译、TTS、
--           智能客服、草稿箱、内容日历、小红书质检/改写
--   Pro：  + 抖音/知乎文案、办公文档/会议、文档翻译、音色设计、
--           基础电商（套图/白底/换背景/爆款复刻）、
--           小红书选题/封面/置顶评论、公众号工作台、数据分析
--   Pro+：+ 营销总开关与 B站/公众号文案、AI 视频、完整电商、
--           PPT、代码生成/审查、音色克隆/ASR、报表与数据源、
--           AI Agent、任务市场、Canvas 动画
--   Ultra：+ 代码安全审计、文本审核、图像审核、任务市场高级权益
-- ============================================================

-- 免费版（level 1）：体验核心创作能力，积分按量计费
UPDATE membership_benefit
SET permission_codes = JSON_ARRAY(
        -- 内容营销：2 个基础平台
        'user:marketing:xiaohongshu', 'user:marketing:weibo',
        -- 图文与视频创作
        'user:video_script', 'user:ai_image',
        -- 办公与翻译
        'user:translate_text',
        -- 语音与智能助手
        'user:voice:tts', 'chatbot:use', 'chatbot:kb',
        -- 运营工具
        'user:drafts', 'user:content_calendar',
        -- 小红书工作台：质检与改写用于内容打磨
        'user:xhs_review', 'user:xhs_rewrite'
    )
WHERE level = 1;

-- 专业版（level 2）：在免费版基础上开放多平台、办公协作与基础电商
UPDATE membership_benefit
SET permission_codes = JSON_ARRAY(
        -- 内容营销：+ 抖音 / 知乎
        'user:marketing:xiaohongshu', 'user:marketing:douyin',
        'user:marketing:weibo', 'user:marketing:zhihu',
        -- 图文与视频创作
        'user:video_script', 'user:ai_image',
        -- 电商视觉：基础套图能力
        'user:ecommerce:product_set', 'user:ecommerce:white_bg',
        'user:ecommerce:change_bg', 'user:ecommerce:replica',
        -- 办公与翻译：+ 文档 / 会议 / 文档翻译
        'user:office_document', 'user:office_meeting', 'user:translate_text',
        'user:translate_document',
        -- 语音与智能助手：+ 音色设计
        'user:voice:tts', 'user:voice:tts_design', 'chatbot:use', 'chatbot:kb',
        -- 数据与运营
        'data:use', 'user:drafts', 'user:content_calendar',
        -- 小红书工作台：+ 选题 / 封面 / 置顶评论
        'user:xhs_review', 'user:xhs_rewrite', 'user:xhs_topic_plan',
        'user:xhs_cover_plan', 'user:xhs_pinned_comment',
        -- 公众号工作台
        'user:wechat_article', 'user:wechat_article_brief',
        'user:wechat_article_write', 'user:wechat_article_review'
    )
WHERE level = 2;

-- 高级版（level 3）：在专业版基础上开放视频、完整电商、研发与自动化能力
UPDATE membership_benefit
SET permission_codes = JSON_ARRAY(
        -- 内容营销：总开关 + 全部 6 个平台
        'user:marketing', 'user:marketing:xiaohongshu', 'user:marketing:douyin',
        'user:marketing:bilibili', 'user:marketing:wechat',
        'user:marketing:weibo', 'user:marketing:zhihu',
        -- 图文与视频创作：+ AI 视频
        'user:video_script', 'user:ai_image', 'user:ai_video',
        -- 电商视觉：+ A+ 详情 / 服饰穿搭 / 详情页 / 多视角
        'user:ecommerce:product_set', 'user:ecommerce:white_bg',
        'user:ecommerce:change_bg', 'user:ecommerce:replica',
        'user:ecommerce:aplus', 'user:ecommerce:wearing',
        'user:ecommerce:detail_page', 'user:ecommerce:multi_view',
        -- 办公与研发：+ PPT / 代码生成 / 代码审查
        'user:office_document', 'user:office_meeting', 'user:office_ppt',
        'user:code_generator', 'user:code_reviewer',
        'user:translate_text', 'user:translate_document',
        -- 语音与智能助手：+ 音色克隆 / ASR / AI Agent
        'user:voice:tts', 'user:voice:tts_design', 'user:voice:tts_clone',
        'user:voice:asr', 'chatbot:use', 'chatbot:kb', 'aiagent:use',
        -- 数据与运营：+ 报表 / 数据源 / 任务市场 / Canvas 动画
        'data:use', 'data:report', 'data:source',
        'user:drafts', 'user:content_calendar',
        'aitoearn:use', 'user:canvas_animate',
        -- 小红书工作台
        'user:xhs_review', 'user:xhs_rewrite', 'user:xhs_topic_plan',
        'user:xhs_cover_plan', 'user:xhs_pinned_comment',
        -- 公众号工作台
        'user:wechat_article', 'user:wechat_article_brief',
        'user:wechat_article_write', 'user:wechat_article_review'
    )
WHERE level = 3;

-- 旗舰版（level 4）：在高级版基础上开放安全审核与任务市场高级权益
UPDATE membership_benefit
SET permission_codes = JSON_ARRAY(
        -- 内容营销：总开关 + 全部 6 个平台
        'user:marketing', 'user:marketing:xiaohongshu', 'user:marketing:douyin',
        'user:marketing:bilibili', 'user:marketing:wechat',
        'user:marketing:weibo', 'user:marketing:zhihu',
        -- 图文与视频创作
        'user:video_script', 'user:ai_image', 'user:ai_video',
        -- 电商视觉：完整 8 项
        'user:ecommerce:product_set', 'user:ecommerce:white_bg',
        'user:ecommerce:change_bg', 'user:ecommerce:replica',
        'user:ecommerce:aplus', 'user:ecommerce:wearing',
        'user:ecommerce:detail_page', 'user:ecommerce:multi_view',
        -- 办公与研发：+ 代码安全审计
        'user:office_document', 'user:office_meeting', 'user:office_ppt',
        'user:code_generator', 'user:code_reviewer', 'user:security_audit',
        'user:translate_text', 'user:translate_document',
        -- 语音与智能助手
        'user:voice:tts', 'user:voice:tts_design', 'user:voice:tts_clone',
        'user:voice:asr', 'chatbot:use', 'chatbot:kb', 'aiagent:use',
        -- 数据与运营：+ 任务市场高级权益 / 文本审核 / 图像审核
        'data:use', 'data:report', 'data:source',
        'user:drafts', 'user:content_calendar',
        'aitoearn:use', 'aitoearn:market',
        'user:canvas_animate', 'user:audit_text', 'user:audit_image',
        -- 小红书工作台
        'user:xhs_review', 'user:xhs_rewrite', 'user:xhs_topic_plan',
        'user:xhs_cover_plan', 'user:xhs_pinned_comment',
        -- 公众号工作台
        'user:wechat_article', 'user:wechat_article_brief',
        'user:wechat_article_write', 'user:wechat_article_review'
    )
WHERE level = 4;
