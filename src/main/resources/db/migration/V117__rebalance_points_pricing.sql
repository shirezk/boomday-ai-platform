-- ============================================================
-- V117__rebalance_points_pricing.sql
-- 全量重配积分：视频最高、图片中等、LLM 最低，并按具体模型区分档位
-- 1) 功能积分（兜底价）：LLM 1~4 分，图片 8~60 分，视频 25~120 分
-- 2) 模型积分（实际计费）：文本 1~4 分/次，图片 8~20 分/张，视频 70~180 分/次
-- 3) 计费优先级：模型 points_cost > 功能积分 > 代码内默认值
-- 说明：模型积分按一次生成计费；视频时长/分辨率差异通过模型档位区分（Lite/Highspeed/H3）。
-- 幂等：UPDATE 天然幂等；INSERT ... ON DUPLICATE KEY UPDATE 只改价格，不覆盖启停状态。
-- ============================================================

-- ----------------------------
-- 1. 功能积分兜底价（模型未单独配置时使用）
-- ----------------------------
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
-- 文本 / LLM（最低档）
('marketing:generate', 'AI营销内容生成', 'marketing', 'marketing', 2, 1, '文本生成兜底积分'),
('marketing:publish', 'AI营销内容发布', 'marketing', 'marketing', 3, 1, '发布编排兜底积分'),
('chatbot:chat', '智能对话', 'chatbot', 'chatbot', 1, 1, '智能客服单次兜底积分'),
('chatbot_chat', '智能对话', 'chatbot', 'chatbot', 1, 1, '智能客服单次兜底积分(历史编码)'),
('office_summarize', '文档摘要', 'office', 'office', 2, 1, '文档摘要/提取/改写'),
('office_extract', '文档信息提取', 'office', 'office', 2, 1, '文档信息提取'),
('office_rewrite', '文档文本改写', 'office', 'office', 2, 1, '文档文本改写'),
('office_translate', '文档文本翻译', 'office', 'office', 2, 1, '文档文本翻译'),
('office_meeting_transcribe', '会议转写', 'office', 'office', 2, 1, '会议转写'),
('office_meeting_summary', '会议纪要', 'office', 'office', 2, 1, '会议纪要'),
('office_meeting_todos', '会议待办', 'office', 'office', 1, 1, '会议待办提取'),
('office_ppt', 'PPT大纲生成', 'office', 'office', 4, 1, 'PPT 大纲生成'),
('translate_text', '文本翻译', 'translate', 'translate', 1, 1, '文本翻译'),
('translate_document', '文档翻译', 'translate', 'translate', 4, 1, '文档翻译'),
('code_generate', '代码生成', 'code', 'code', 2, 1, '代码生成'),
('code_explain', '代码解释', 'code', 'code', 1, 1, '代码解释'),
('code_optimize', '代码优化', 'code', 'code', 2, 1, '代码优化'),
('code_comment', '代码注释', 'code', 'code', 1, 1, '代码注释'),
('code_review', '代码审查', 'code', 'code', 2, 1, '代码审查'),
('code_test', '代码测试生成', 'code', 'code', 2, 1, '代码测试用例生成'),
('code_refactor', '代码重构', 'code', 'code', 2, 1, '代码重构建议'),
('data_query', '自然语言查询', 'data', 'data', 2, 1, '自然语言查询'),
('data_optimize', 'SQL优化', 'data', 'data', 2, 1, 'SQL 优化'),
('data_security_audit', 'SQL安全审计', 'data', 'data', 2, 1, 'SQL 安全审计'),
('db_design_generate', '数据库设计', 'data', 'data', 3, 1, '数据库设计生成'),
('audit_text', '文本审核', 'audit', 'audit', 1, 1, '文本审核'),
('security_audit', '安全审计', 'security', 'security', 2, 1, '安全审计'),
('content_optimize', '内容优化', 'content', 'content', 1, 1, '内容优化'),
('image_prompt_generate', 'AI代写生图提示词', 'content', 'content', 1, 1, '生图提示词生成'),
('ai_agent_chat', 'AI Agent对话', 'agent', 'agent', 1, 1, 'AI Agent 对话'),
('prd_generate', 'PRD生成', 'document', 'document', 3, 1, 'PRD 生成'),
('prd_user_stories', '用户故事生成', 'document', 'document', 2, 1, 'PRD 用户故事生成'),
('document_generate', '技术文档生成', 'document', 'document', 3, 1, '技术文档生成'),
('task_breakdown', 'AI任务拆解', 'task', 'task', 2, 1, 'AI 任务拆解'),
('video:script', '视频脚本生成', 'ai_create', 'ai_create', 2, 1, '视频脚本/分镜文本生成'),
('video_prompt_optimize', '视频脚本优化', 'video', 'video', 2, 1, '视频提示词优化'),
('video_ecommerce_script', '电商视频脚本', 'video', 'video', 2, 1, '电商商品视频脚本'),
('video_viral_analyze', '爆款视频分析', 'video', 'video', 3, 1, '爆款视频结构分析'),
-- 图片（中等档）
('image:generate', 'AI图片生成', 'ai_create', 'ai_create', 10, 1, '图片生成兜底积分(按张)'),
('audit_image', '图像审核', 'audit', 'audit', 2, 1, '图像审核'),
('canvas_animate', 'Canvas动画生成', 'canvas', 'canvas', 8, 1, 'Canvas 动画生成'),
('ecommerce:product_set', '电商-商品套图', 'ecommerce', 'ai_create', 40, 1, '商品套图(7张)'),
('ecommerce:aplus', '电商-A+详情', 'ecommerce', 'ai_create', 24, 1, 'A+详情页图文'),
('ecommerce:wearing', '电商-服饰穿搭', 'ecommerce', 'ai_create', 20, 1, '服饰穿搭(4张)'),
('ecommerce:replica', '电商-爆款图复刻', 'ecommerce', 'ai_create', 20, 1, '爆款图复刻(4张)'),
('ecommerce:detail_page', '电商-详情页', 'ecommerce', 'ai_create', 60, 1, '详情页整套(最多12张)'),
('ecommerce:change_bg', '电商-商品换背景', 'ecommerce', 'ai_create', 15, 1, '换背景(4张)'),
('ecommerce:white_bg', '电商-商品白底图', 'ecommerce', 'ai_create', 15, 1, '白底图(最多10张)'),
('ecommerce:multi_view', '电商-商品多视角图', 'ecommerce', 'ai_create', 20, 1, '多视角图(最多8张)'),
('ecommerce:ai_write', '电商-AI帮写', 'ecommerce', 'ai_create', 2, 1, 'AI 帮写商品卖点'),
-- 视频（最高档）
('video:generate', 'AI视频生成', 'ai_create', 'ai_create', 120, 1, '视频生成兜底积分(按次)'),
('video:agent', '视频Agent', 'ai_create', 'ai_create', 120, 1, '视频Agent分镜生成(按镜头)'),
('video:compose', '视频合成导出', 'ai_create', 'ai_create', 25, 1, '短视频剪辑/字幕/合成'),
('video_ad_agent', '视频广告Agent', 'agent', 'agent', 15, 1, '视频广告 Agent 编排'),
-- 语音
('voice_tts', '语音合成', 'voice', 'voice', 2, 1, '语音合成'),
('voice_asr', '语音识别', 'voice', 'voice', 1, 1, '语音识别')
ON DUPLICATE KEY UPDATE points_cost = VALUES(points_cost);

-- ----------------------------
-- 2. 模型积分：文本模型最低（1~4 分/次）
-- ----------------------------
UPDATE sys_llm_model
SET points_cost = CASE
    WHEN LOWER(model_name) LIKE '%flash%' THEN 1
    WHEN LOWER(model_name) LIKE '%turbo%' THEN 1
    WHEN LOWER(model_name) LIKE '%deepseek%chat%' THEN 2
    WHEN LOWER(model_name) LIKE '%abab%' THEN 2
    WHEN LOWER(model_name) LIKE '%mimo%' THEN 2
    WHEN LOWER(model_name) LIKE '%pro%' THEN 4
    WHEN LOWER(model_name) LIKE '%max%' OR LOWER(model_name) LIKE '%plus%'
         OR LOWER(model_name) LIKE '%ultra%' THEN 4
    WHEN LOWER(model_name) LIKE '%glm-4%' THEN 3
    ELSE 2
END
WHERE model_type = 'text';

-- ----------------------------
-- 3. 模型积分：图片中等（8~20 分/张）
-- ----------------------------
UPDATE sys_llm_model
SET points_cost = CASE
    WHEN LOWER(model_name) LIKE '%image-01%' OR LOWER(model_name) LIKE '%minimax%image%' THEN 12
    WHEN LOWER(model_name) LIKE '%glm%image%' OR LOWER(model_name) LIKE '%cogview%' THEN 8
    WHEN LOWER(model_name) LIKE '%seedream%' THEN 12
    WHEN LOWER(model_name) LIKE '%dall%' OR LOWER(model_name) LIKE '%gpt%image%' THEN 20
    ELSE 10
END
WHERE model_type = 'image';

-- ----------------------------
-- 4. 模型积分：视频最高（70~180 分/次）
--    H3-Max 先判档，避免被通用 H3 规则覆盖
-- ----------------------------
UPDATE sys_llm_model
SET points_cost = CASE
    WHEN LOWER(model_name) LIKE '%h3%max%' THEN 180
    WHEN LOWER(model_name) LIKE '%h3%highspeed%' THEN 110
    WHEN LOWER(model_name) LIKE '%h3%lite%' THEN 70
    WHEN LOWER(model_name) LIKE '%h3%' THEN 150
    WHEN LOWER(model_name) LIKE '%cogvideo%' THEN 100
    WHEN LOWER(model_name) LIKE '%hailuo%' THEN 100
    WHEN LOWER(model_name) LIKE '%seedance%' THEN 120
    ELSE 100
END
WHERE model_type = 'video';

-- ----------------------------
-- 5. 其他模型类型：语音/向量等保持低档，避免按次计费异常
-- ----------------------------
UPDATE sys_llm_model
SET points_cost = CASE
    WHEN model_type = 'tts' THEN 2
    WHEN model_type = 'asr' THEN 1
    WHEN model_type = 'voice_clone' THEN 8
    WHEN model_type = 'voice_design' THEN 5
    WHEN model_type = 'embedding' THEN 1
    ELSE points_cost
END
WHERE model_type IN ('tts', 'asr', 'voice_clone', 'voice_design', 'embedding');
