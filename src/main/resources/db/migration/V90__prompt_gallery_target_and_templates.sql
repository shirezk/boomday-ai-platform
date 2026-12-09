-- ============================================================
-- V90__prompt_gallery_target_and_templates.sql
-- 提示词模板库升级：
-- 1. sys_prompt 增加 target_path / target_params，支持「使用此模板」跳转目标功能页并预填参数
-- 2. 隐藏历史内部提示词（system/user/default/skill/fallback），模板库只展示精选模板
-- 3. 新增 16 个可直接使用的完整模板（文案/视频/图像/电商/办公/数据/开发/语音/营销）
-- ============================================================

-- ---------- 1. 新增字段（幂等） ----------
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_prompt' AND COLUMN_NAME = 'target_path');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE sys_prompt ADD COLUMN target_path VARCHAR(128) NULL COMMENT ''模板适用页面路径(模板库一键使用跳转)''',
    'SELECT ''target_path already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_prompt' AND COLUMN_NAME = 'target_params');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE sys_prompt ADD COLUMN target_params TEXT NULL COMMENT ''模板预填参数(JSON字符串)''',
    'SELECT ''target_params already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------- 2. 历史内部提示词从模板库下线（保留管理员自建模板） ----------
UPDATE sys_prompt SET is_public = 0
WHERE is_public = 1
  AND code NOT LIKE 'gallery_%'
  AND (prompt_type IS NULL OR prompt_type IN ('system', 'user', 'default', 'skill', 'fallback'));

-- ---------- 3. 精选模板 ----------

-- 1. 小红书爆款种草笔记
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_xhs_note', '小红书爆款种草笔记', '小红书', 'template', 'marketing',
'你是小红书爆款种草文案专家。请按「痛点切入 → 产品方案 → 效果验证 → 行动号召」的结构，输出 3 篇风格不同的笔记：
篇一【种草干货风】：直击目标人群的核心痛点，给出 3 步可执行的使用方法，并描述前后对比效果。
篇二【故事共鸣风】：用第一人称场景故事带入，包含场景冲突、尝试失败、产品救场、情绪反转。
篇三【清单盘点风】：用「N 个理由」或「N 步搞定」结构，信息密度高，方便收藏转发。
每篇必须包含：emoji 开头的吸睛标题、口语化正文（每段不超过 3 行）、3 个以上真实使用场景、效果证明、明确的收藏/关注/购买引导、3-5 个话题标签、配图建议。
字数控制：单篇正文 600 字以内，3 篇合计不超过 1200 字，直接输出 Markdown。',
'["brand","topic","sellingPoints","targetUser"]', '文案', '小红书,种草,爆款,笔记,转化', 0, 1, 1, 'published',
'从痛点场景切入，输出 3 篇不同风格的种草笔记，含标题、正文、配图建议与话题标签。', '/generate',
'{"platform":"小红书","brand":"","topic":"秋冬通勤穿搭推荐","userPrompt":"请围绕品牌卖点与目标人群，输出 3 篇风格不同的小红书种草笔记，包含标题、正文、使用场景、效果证明、话题标签与配图建议。"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_xhs_note');

-- 2. 抖音爆款短视频脚本
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_douyin_script', '抖音爆款短视频脚本', '抖音', 'template', 'marketing',
'你是抖音短视频脚本编剧。请按「3 秒钩子 → 痛点放大 → 主题展开 → 情绪反转 → 行动号召」的节奏，输出一个 30 秒竖屏脚本。
必须包含：标题、时长、BGM 建议、热点结合说明、5-8 行分镜表（列：分镜、时间、画面描述、口播文案、字幕）、3-5 个话题标签。
要求：第一秒即出现强钩子；每 3-5 秒一个信息点；画面描述具体到景别、构图、动作和画面元素，可直接拍摄；口播口语化、短句为主；字幕突出关键词。直接输出 Markdown，不要 JSON。',
'["topic","style","duration","hotTopic"]', '视频', '抖音,短视频,脚本,分镜,钩子', 0, 1, 1, 'published',
'强钩子 + 情绪反转的 30 秒竖屏脚本，含完整分镜表、口播、字幕与 BGM 建议。', '/video-script',
'{"platform":"抖音","duration":"30s","style":"剧情","topic":"关于爱情，我终于想明白了几件事"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_douyin_script');

-- 3. 公众号深度长文
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_wechat_article', '公众号深度长文', '微信公众号', 'template', 'marketing',
'你是微信公众号长图文作者。请围绕主题输出 1 篇 1200-1800 字的深度文章：
结构：吸睛标题 → 深度导语（3 句话点明核心观点）→ 3-5 个带小标题的章节（逻辑递进：现象 → 原因 → 方法 → 案例）→ 结尾行动号召。
要求：每段不超过 4 行；至少引用 2 个可验证的数据或案例；自然融入品牌解决方案，不硬广；给出读者可立即执行的建议；结尾引导关注、转发或咨询。直接输出 Markdown。',
'["brand","topic","targetUser","hotTopic"]', '文案', '公众号,长文,深度,品牌,转化', 0, 1, 1, 'published',
'1200-1800 字结构化深度长文，含导语、分章节论证、案例支撑与行动号召。', '/generate',
'{"platform":"微信公众号","brand":"","topic":"为什么越努力越焦虑","userPrompt":"请围绕主题输出一篇 1200-1800 字的公众号深度长文，结构包含吸睛标题、深度导语、3-5 个分章节、案例与数据支撑、结尾行动号召。"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_wechat_article');

-- 4. 微博热搜借势文案
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_weibo_hot', '微博热搜借势文案', '微博', 'template', 'marketing',
'你是微博热点营销文案作者。请结合指定热点，输出 3 条不同角度的借势短文案：
情绪共鸣型：前 10 个字制造情绪钩子，引发转发。
产品安利型：把品牌卖点转化为与热点相关的具体利益点。
互动提问型：以反问或投票引导评论。
每条 140 字以内，含 2-3 个话题标签（1 个热点话题 + 1 个内容话题 + 1 个品牌话题）、1 条配图建议、明确的互动引导。三条之间用单独一行 --- 分隔，直接输出文本。',
'["brand","hotTopic","topic"]', '文案', '微博,热搜,借势,话题,互动', 0, 1, 1, 'published',
'结合实时热搜输出 3 条不同角度的 140 字借势文案，含话题标签与互动引导。', '/generate',
'{"platform":"微博","brand":"","topic":"今日热搜话题借势","userPrompt":"请结合当前热点输出 3 条不同角度的微博借势短文案（情绪共鸣型、产品安利型、互动提问型），每条 140 字以内，包含话题标签、配图建议与互动引导。"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_weibo_hot');

-- 5. 商品种草短视频四步工作流
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_video_agent', '商品种草短视频四步工作流', '抖音', 'template', 'marketing',
'你是电商短视频导演。请为商品生成一支 15-20 秒竖屏种草短片方案：
1. 分镜脚本：3 秒钩子 + 产品特写 + 使用场景 + 卖点字幕 + 行动号召，逐镜给出画面、口播、字幕。
2. 关键帧画面：描述首帧与转场帧的构图、光线、材质细节，保持商品外观一致。
3. 视频生成提示词：英文描述主体、镜头运动、光影与画质。
4. 合成建议：镜头顺序、转场方式、BGM 情绪与卡点、字幕样式。
要求：突出商品真实使用价值，不夸大功效，符合平台广告规范。直接输出 Markdown。',
'["topic","totalDuration","aspectRatio","style","platform"]', '视频', '短视频,分镜,关键帧,商品视频,合成', 0, 1, 1, 'published',
'从分镜到关键帧、视频提示词与合成建议的完整商品短视频工作流。', '/video-agent',
'{"topic":"秋冬保温杯种草短视频","totalDuration":"20","aspectRatio":"9:16","style":"种草测评","platform":"抖音"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_video_agent');

-- 6. 节日大促主视觉
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_ai_kv', '节日大促主视觉', 'AI图片生成', 'template', 'marketing',
'你是电商视觉创意总监。请输出一段可直接用于 AI 生图的英文提示词（Prompt），要求：
主体：节日礼盒或主推商品，位于画面视觉中心；
风格：节日大促氛围，红金配色，高级质感，轻奢感；
构图：竖版海报，上方与右侧预留标题文案留白区；
光影：柔和棚拍光 + 金色轮廓光，细腻材质反射；
画质：ultra realistic, high detail, 4k, commercial photography, clean background。
只输出纯英文提示词，不要解释。',
'["imagePrompt","imageStyle","aspectRatio"]', '图像', 'AI配图,主视觉,海报,大促,电商', 0, 1, 1, 'published',
'生成红金节日氛围的竖版大促主视觉，预留标题留白区，适合双11与黑五。', '/ai-image',
'{"imagePrompt":"E-commerce festival campaign key visual, red and gold gift box hero product centered, premium luxurious texture, vertical poster composition, clean negative space for headline at top right, soft studio lighting with golden rim light, ultra realistic, high detail, 4k, commercial photography","imageStyle":"节日大促","aspectRatio":"9:16"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_ai_kv');

-- 7. 亚马逊 A+ 详情
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_ecom_aplus', '亚马逊 A+ 详情', '电商', 'template', 'ecommerce',
'你是跨境电商 A+ 页面策划。请按亚马逊 A+ 标准结构输出完整内容：
1. 品牌故事模块：80-120 词，讲清品牌初心与差异化价值。
2. 核心卖点模块：3-4 个卖点，每个含小标题、一句利益点、支撑证据。
3. 场景展示模块：2-3 个使用场景，描述画面构图与文案。
4. 对比表模块：本品与普通产品的 4 项关键差异。
5. 规格参数模块：材质、尺寸、重量、包装清单。
6. 售后保障模块：质保与退换说明。
要求：文案简洁、利益点前置，符合平台合规要求，直接输出 Markdown。',
'["brand","title","sellingPoints"]', '电商', '亚马逊,A+详情,跨境,品牌故事,卖点', 0, 1, 1, 'published',
'按亚马逊 A+ 结构生成品牌故事、卖点、场景、对比表与规格模块的完整文案。', '/ecommerce-aplus',
'{"brand":"Nordic Home","title":"可折叠布艺收纳箱","sellingPoints":"加厚牛津布、承重 30kg、可折叠省空间、双侧提手"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_ecom_aplus');

-- 8. 商品换背景·秋冬暖调
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_ecom_bg', '商品换背景·秋冬暖调', '电商', 'template', 'ecommerce',
'你是电商场景图设计师。请在严格保留商品主体、材质与颜色的前提下，生成换背景提示词与场景方案：
场景：秋冬暖调家居空间，木质桌面、针织毯、暖色台灯与飘落银杏叶；
光线：侧逆光营造氛围，商品边缘有柔和轮廓光；
构图：商品位于视觉中心偏下，上方留出文案空间；
要求：商品占比 40%-50%，投影自然，色彩统一，避免喧宾夺主。
请输出：场景说明、中文画面描述、英文生图提示词三部分，直接输出 Markdown。',
'["customScene","aspectRatio"]', '电商', '换背景,场景图,秋冬,氛围,商品', 0, 1, 1, 'published',
'保留商品主体与材质，替换为秋冬暖调家居场景，输出中文描述与英文提示词。', '/ecommerce-change-bg',
'{"customScene":"秋冬暖调家居场景：木质桌面、针织毯、暖色台灯与飘落银杏叶，侧逆光氛围，商品居中偏下并保留自然投影","aspectRatio":"1:1"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_ecom_bg');

-- 9. 新品发布 PPT
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_ppt_launch', '新品发布 PPT', '办公', 'template', 'office',
'你是资深发布会策划。请为新品发布生成 10-12 页 PPT 大纲，每页包含：页面标题、核心信息（不超过 30 字）、要点（2-4 条）、视觉建议（图表/产品图/场景图）、演讲备注（1-2 句）。
结构：封面 → 行业痛点 → 市场机会 → 产品亮相 → 三大核心卖点 → 技术亮点 → 使用场景 → 用户证言 → 价格与权益 → 发布节奏 → 行动号召。
要求：逻辑递进、信息克制、每页只讲一个重点，直接输出 Markdown。',
'["topic","requirements","brand"]', '办公', 'PPT,新品发布,大纲,发布会,演讲', 0, 1, 1, 'published',
'生成 10-12 页新品发布 PPT 大纲，含每页标题、要点、视觉建议与演讲备注。', '/office/ppt',
'{"topic":"新品发布 PPT","requirements":"面向渠道与媒体，突出三大核心卖点、技术亮点、使用场景与价格权益，风格简洁有质感，共 10-12 页"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_ppt_launch');

-- 10. 接口技术文档
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_doc_api', '接口技术文档', '技术文档', 'template', 'document',
'你是资深后端技术文档工程师。请为接口输出符合 OpenAPI 风格说明的完整中文文档：
1. 接口概述：用途、适用场景、调用方式。
2. 请求说明：Method、Path、鉴权方式、Header、Query/Path 参数表（字段、类型、必填、说明）、Body 示例。
3. 响应说明：成功响应结构、字段表、示例 JSON、常见错误码与处理建议。
4. 调用示例：curl 与一种常用语言的 SDK 示例。
5. 注意事项：限流、幂等、分页与版本兼容说明。
要求：字段命名与示例一致，说明准确，可直接作为开发联调文档，直接输出 Markdown。',
'["description","type","language"]', '开发', '技术文档,API,接口,联调,OpenAPI', 0, 1, 1, 'published',
'生成包含请求/响应参数表、示例 JSON、错误码与调用示例的接口文档。', '/document/generator',
'{"description":"用户内容生成接口：POST /api/user/generate，Bearer JWT 鉴权，请求包含 brand、platform、taskType、llmModel 等字段，返回任务 ID 与生成内容，需要说明限流、幂等与常见错误码","type":"api","language":"zh"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_doc_api');

-- 11. 产品需求文档 PRD
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_prd', '产品需求文档 PRD', '办公', 'template', 'product',
'你是资深产品经理。请输出一份可评审的 PRD：
1. 背景与目标：业务背景、要解决的问题、可量化目标。
2. 用户与场景：目标用户画像、核心使用场景、用户旅程。
3. 功能需求：按模块拆解，每个功能包含描述、优先级（P0/P1/P2）、验收标准（Given/When/Then）。
4. 流程与状态：主流程步骤、异常分支、关键状态流转。
5. 非功能需求：性能、权限、合规、埋点指标。
6. 上线计划：灰度策略、里程碑与风险。
要求：范围清晰、验收标准可测试，直接输出 Markdown。',
'["idea","productType","targetUser","coreFeatures"]', '办公', 'PRD,需求文档,产品,验收标准,优先级', 0, 1, 1, 'published',
'输出含背景目标、用户场景、功能清单、验收标准与上线计划的完整 PRD。', '/product/prd',
'{"idea":"AI 营销内容生成平台新增视频脚本分镜能力","productType":"SaaS 内容生产工具","targetUser":"品牌市场与内容运营人员","coreFeatures":"分镜脚本生成、关键词与时长配置、一键生成视频、任务历史与结果下载"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_prd');

-- 12. 数据库表结构设计
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_db_schema', '数据库表结构设计', '数据库设计', 'template', 'data',
'你是资深数据库架构师。请根据业务需求输出表结构设计方案：
1. 设计思路：业务实体识别、关系说明、范式与冗余取舍。
2. 表清单：每张表的用途与关联关系。
3. 建表语句：字段名、类型、是否为空、默认值、注释、主键与索引，给出可直接执行的 SQL。
4. 索引与性能：高频查询对应的索引设计及原因。
5. 扩展性建议：分表、归档与字段预留策略。
要求：命名规范统一（snake_case）、字符集 utf8mb4、时间字段使用 DATETIME，直接输出 Markdown。',
'["requirement","databaseType"]', '数据', '数据库,表结构,SQL,索引,建模', 0, 1, 1, 'published',
'根据业务需求输出实体关系、建表 SQL、索引设计与扩展建议。', '/data/db-design',
'{"requirement":"营销内容生成平台：用户、品牌、生成任务、任务结果、积分流水、会员订单。需要支持按用户与时间查询任务历史，积分流水需可追溯","databaseType":"MySQL"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_db_schema');

-- 13. 业务代码生成
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_code_gen', '业务代码生成', '代码生成', 'template', 'code',
'你是资深后端工程师。请根据需求生成可直接运行的生产级代码：
1. 方案说明：核心思路、依赖与关键取舍（3-5 条）。
2. 完整代码：包含包结构、类/函数、异常处理、参数校验与必要注释。
3. 使用示例：如何调用与集成。
4. 测试用例：覆盖正常流程与 2 个边界场景。
5. 注意事项：并发、幂等、性能与安全风险。
要求：代码风格统一、命名清晰、避免伪代码，直接输出 Markdown 代码块。',
'["description","language"]', '开发', '代码生成,后端,接口,测试,最佳实践', 0, 1, 1, 'published',
'根据需求生成含方案说明、完整代码、调用示例与测试用例的生产级实现。', '/code/generator',
'{"description":"基于 Spring Boot 3 + MyBatis-Plus 实现内容生成任务的创建、状态流转与结果保存服务，要求支持事务、幂等与失败重试","language":"Java"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_code_gen');

-- 14. 营销口播配音稿
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_tts_script', '营销口播配音稿', '语音合成', 'template', 'voice',
'你是广告配音文案编剧。请输出一段 20-30 秒、适合 TTS 朗读的口播稿：
要求：开头 3 秒抓住注意力；句子短、节奏明快、避免生僻字与多音字；包含痛点、卖点、利益点与行动号召；语气自然口语化，标注必要的停顿（用 / 表示）。
请同时输出：正常语速版、稍快促销版两个版本，并给出语速、音色与情绪建议。直接输出 Markdown。',
'["text"]', '语音', '配音,口播,TTS,广告,促销', 0, 1, 1, 'published',
'生成 20-30 秒适合 TTS 的口播稿，含停顿标注、双版本与音色建议。', '/voice/tts',
'{"text":"【口播稿】还在为秋冬穿搭发愁吗？/ 一件外套，三种风格。/ 通勤、约会、出游，一件搞定。/ 柔软亲肤，不起球不褪色。/ 现在下单，立享限时优惠。/ 点击下方链接，把温暖带回家。"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_tts_script');

-- 15. Canvas 动效脚本
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_canvas_anim', 'Canvas 动效脚本', 'Canvas动画', 'template', 'canvas',
'你是前端动效设计师。请把需求拆解为可实现的 Canvas 动画脚本：
1. 动效目标：希望传达的情绪与视觉重点。
2. 分镜节奏：每个阶段的时间、元素、运动方式与缓动曲线。
3. 参数设计：粒子数量、尺寸、颜色、透明度、速度、重力/阻力等。
4. 技术实现要点：requestAnimationFrame 循环、离屏渲染、性能优化与适配方案。
5. 完整可运行示例：HTML + JavaScript（Canvas 2D），包含初始化、动画循环与销毁逻辑。
直接输出 Markdown，代码放入代码块。',
'["description","style","width","height"]', '图像', 'Canvas,动画,粒子,动效,前端', 0, 1, 1, 'published',
'把动效需求拆解为节奏、参数与技术要点，并输出可运行的 Canvas 示例代码。', '/canvas/animate',
'{"description":"粒子星空背景：深色渐变天空，数百个粒子缓慢漂移并闪烁，鼠标移动时粒子产生轻微排斥，整体呈现静谧科技感","style":"tech","width":"800","height":"600"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_canvas_anim');

-- 16. 广告投放脚本
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags, usage_count, is_public, enabled, status, remark, target_path, target_params, create_time, update_time)
SELECT 'gallery_ad_agent', '广告投放脚本', '广告Agent', 'template', 'marketing',
'你是效果广告优化师兼短视频编剧。请为投放生成一份可执行的广告脚本：
1. 投放策略：目标人群、核心卖点排序、差异化钩子。
2. 15 秒脚本：3 秒钩子 + 痛点 + 产品解决方案 + 限时利益点 + 行动号召。
3. 30 秒脚本：补充使用场景、信任背书与对比演示。
4. 字幕与口播：短句、关键词加粗、促单话术自然不夸大。
5. 素材建议：前 3 秒画面、产品特写与结尾 CTA 卡点。
6. 合规提示：避免绝对化用语与虚假承诺。
直接输出 Markdown。',
'["productName","sellingPoints","targetAudience","platform","budget"]', '营销', '广告,投放,脚本,转化,合规', 0, 1, 1, 'published',
'输出投放策略与 15/30 秒广告脚本，含字幕、素材建议与合规提示。', '/ad-agent',
'{"productName":"秋冬保温杯","sellingPoints":"12 小时保温、轻量便携、一键开盖","targetAudience":"通勤上班族与学生","platform":"抖音","marketingGoal":"提升转化","budget":"5000","duration":30,"extraRequirement":"突出 12 小时保温、轻量便携与限时买一送一，风格年轻活泼"}',
NOW(), NOW() WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_ad_agent');
