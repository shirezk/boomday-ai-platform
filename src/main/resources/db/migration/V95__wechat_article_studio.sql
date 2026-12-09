-- ============================================================
-- V95__wechat_article_studio.sql
-- 公众号推文工作台：选题简报 / 正文写作 / 发布前质检（去 AI 味）
-- 1. 文章项目表
-- 2. C 端权限码并挂到所有会员等级
-- 3. 功能积分配置
-- 4. 模板库条目，支持一键跳转工作台并预填参数
-- 幂等：建表 IF NOT EXISTS，INSERT 使用 NOT EXISTS，权限追加使用 JSON_CONTAINS 守卫
-- ============================================================

-- ---------- 1. 文章项目表 ----------
CREATE TABLE IF NOT EXISTS wechat_article_project (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '用户ID',
    title VARCHAR(255) NOT NULL DEFAULT '' COMMENT '文章标题',
    brand VARCHAR(255) NOT NULL DEFAULT '' COMMENT '公众号/品牌名称',
    topic VARCHAR(500) NOT NULL DEFAULT '' COMMENT '文章主题',
    target_user VARCHAR(255) NOT NULL DEFAULT '' COMMENT '目标读者',
    category VARCHAR(64) NOT NULL DEFAULT '' COMMENT '内容品类',
    account_type VARCHAR(32) NOT NULL DEFAULT '个人号' COMMENT '个人号/官号',
    persona VARCHAR(64) NOT NULL DEFAULT '' COMMENT '人设锚点',
    emotion_level VARCHAR(32) NOT NULL DEFAULT '' COMMENT '情绪强度',
    hard_info TEXT COMMENT '硬信息与素材',
    word_count INT DEFAULT NULL COMMENT '目标字数',
    body MEDIUMTEXT COMMENT '正文 Markdown',
    brief_json LONGTEXT COMMENT '选题简报JSON',
    outline_json LONGTEXT COMMENT '文章大纲JSON',
    layout_theme VARCHAR(32) DEFAULT NULL COMMENT '排版配色主题',
    heading_style VARCHAR(8) DEFAULT NULL COMMENT '章节标题样式 A-F',
    cover_images_json TEXT COMMENT '封面图URL数组JSON',
    cover_prompt TEXT COMMENT '封面生图提示词',
    active_step INT NOT NULL DEFAULT 0 COMMENT '当前步骤 0-3',
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/COMPLETED',
    llm_model VARCHAR(64) DEFAULT NULL COMMENT '使用的大模型编码',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_wechat_article_user (user_id, id),
    KEY idx_wechat_article_update (user_id, update_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='公众号文章项目';

-- ---------- 2. C 端权限码 ----------
INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:wechat_article', '公众号推文工作台', '选题、写作、排版与发布自查', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:wechat_article');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:wechat_article_brief', '公众号选题简报', '账号定位、标题、大纲与素材清单', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:wechat_article_brief');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:wechat_article_write', '公众号正文写作', '按简报生成公众号文章', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:wechat_article_write');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:wechat_article_review', '公众号去AI味质检', '段落节奏、缝合词、强调与事实密度检查', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:wechat_article_review');

-- 所有会员等级默认开放（可后续在后台按等级收紧）
UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:wechat_article')
WHERE permission_codes IS NOT NULL
  AND NOT JSON_CONTAINS(permission_codes, JSON_QUOTE('user:wechat_article'));

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:wechat_article_brief')
WHERE permission_codes IS NOT NULL
  AND NOT JSON_CONTAINS(permission_codes, JSON_QUOTE('user:wechat_article_brief'));

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:wechat_article_write')
WHERE permission_codes IS NOT NULL
  AND NOT JSON_CONTAINS(permission_codes, JSON_QUOTE('user:wechat_article_write'));

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:wechat_article_review')
WHERE permission_codes IS NOT NULL
  AND NOT JSON_CONTAINS(permission_codes, JSON_QUOTE('user:wechat_article_review'));

-- ---------- 3. 功能积分配置 ----------
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark)
SELECT 'wechat_article_brief', '公众号选题简报', 'marketing', 'marketing', 2, 1, '账号定位 + 标题 + 大纲 + 素材清单'
WHERE NOT EXISTS (SELECT 1 FROM sys_feature_points WHERE feature_code = 'wechat_article_brief');

INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark)
SELECT 'wechat_article_write', '公众号正文写作', 'marketing', 'marketing', 5, 1, '按简报生成完整公众号文章'
WHERE NOT EXISTS (SELECT 1 FROM sys_feature_points WHERE feature_code = 'wechat_article_write');

INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark)
SELECT 'wechat_article_review', '公众号去AI味质检', 'marketing', 'marketing', 1, 1, '发布前质检 + 改写建议'
WHERE NOT EXISTS (SELECT 1 FROM sys_feature_points WHERE feature_code = 'wechat_article_review');

-- ---------- 4. 模板库条目 ----------
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags,
                        usage_count, is_public, enabled, status, remark, target_path, target_params,
                        create_time, update_time)
SELECT 'gallery_wechat_article_brief', '公众号选题简报', '微信公众号', 'template', 'marketing',
'你是微信公众号推文策划专家。先确定谁在说话（个人号/官号、人设与情绪强度），再按品类方法输出：账号定位与切入角度、3 个标题方案、4-6 章大纲（每章含要点、配图素材、重点句与字数）、3-5 句可截图金句、素材清单与封面生图提示词。标题不超过 30 字，不写标题党；图文穿插是硬要求。',
'["brand","topic","targetUser","category","accountType","persona"]', '微信公众号', '公众号,选题,简报,大纲,策划', 0, 1, 1, 'published',
'先定谁在说话，再按 10 类品类方法给出标题、大纲、金句与素材清单。', '/wechat/studio',
'{"topic":"AI 产品如何讲人话","category":"科技数码"}',
NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_wechat_article_brief');

INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags,
                        usage_count, is_public, enabled, status, remark, target_path, target_params,
                        create_time, update_time)
SELECT 'gallery_wechat_article_write', '公众号推文写作', '微信公众号', 'template', 'marketing',
'你是微信公众号推文写作专家。按选题简报写完整成稿：一到两句一段，长短句交错；禁用「与此同时/不仅如此/值得注意的是/首先其次最后」等缝合语；事实密度优先，保留具体数字、时间、步骤与对比；重点句用加粗，全篇 3-5 处；开头前三行讲清这篇在说什么；结尾落回具体判断或动作。只输出 Markdown：第一行 # 标题，每章用 ## 章节标题。',
'["topic","category","accountType","persona","hardInfo"]', '微信公众号', '公众号,写作,正文,去AI味', 0, 1, 1, 'published',
'按简报生成公众号文章，内置去 AI 味与重点句强调规则。', '/wechat/studio',
'{"topic":"AI 产品如何讲人话","category":"科技数码"}',
NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_wechat_article_write');

INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags,
                        usage_count, is_public, enabled, status, remark, target_path, target_params,
                        create_time, update_time)
SELECT 'gallery_wechat_article_review', '公众号去AI味质检', '微信公众号', 'template', 'marketing',
'你是公众号发布前质检与去 AI 味专家。检查段落节奏（一到两句一段）、缝合词与商业黑话、强调是否 3-5 处、事实密度、开头前三行与结尾落点、标点与口吻。输出综合得分、逐条问题（原文引用 + 修改建议）、整体建议，并给出一版保持事实与篇幅的改写正文。',
'["title","body","category","accountType"]', '微信公众号', '公众号,质检,去AI味,评分,改写', 0, 1, 1, 'published',
'发布前体检段落节奏、AI 味、强调与事实密度，并可一键应用改写。', '/wechat/studio',
'{"topic":"AI 产品如何讲人话","category":"科技数码"}',
NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_wechat_article_review');
