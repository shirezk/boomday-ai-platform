-- ============================================================
-- V91__xhs_studio_and_review.sql
-- 小红书内容工作台：质检 / 改写 / 选题 / 封面 / 置顶评论
-- 1. 新增 C 端权限码并挂到所有会员等级
-- 2. 新增功能积分配置
-- 3. 更新小红书写作 skill（对齐 2026 平台规则）
-- 4. 新增模板库条目，支持一键跳转工作台并预填参数
-- 幂等：INSERT 使用 NOT EXISTS，权限追加使用 JSON_CONTAINS 守卫
-- ============================================================

-- ---------- 1. C 端权限码 ----------
INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:xhs_review', '小红书发布前质检', '标题/合规/AI痕迹/质量评分', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:xhs_review');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:xhs_rewrite', '小红书内容改写', '按平台规则改写标题与正文', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:xhs_rewrite');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:xhs_topic_plan', '小红书选题简报', '选题三问、选题方向与选题矩阵', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:xhs_topic_plan');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:xhs_cover_plan', '小红书封面策划', '封面类型、文案、构图与生图提示词', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:xhs_cover_plan');

INSERT INTO sys_permission (code, name, description, platform)
SELECT 'user:xhs_pinned_comment', '小红书置顶评论', '生成发布后置顶评论', '用户端'
WHERE NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'user:xhs_pinned_comment');

-- 所有会员等级默认开放（可后续在后台按等级收紧）
UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:xhs_review')
WHERE permission_codes IS NOT NULL
  AND NOT JSON_CONTAINS(permission_codes, JSON_QUOTE('user:xhs_review'));

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:xhs_rewrite')
WHERE permission_codes IS NOT NULL
  AND NOT JSON_CONTAINS(permission_codes, JSON_QUOTE('user:xhs_rewrite'));

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:xhs_topic_plan')
WHERE permission_codes IS NOT NULL
  AND NOT JSON_CONTAINS(permission_codes, JSON_QUOTE('user:xhs_topic_plan'));

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:xhs_cover_plan')
WHERE permission_codes IS NOT NULL
  AND NOT JSON_CONTAINS(permission_codes, JSON_QUOTE('user:xhs_cover_plan'));

UPDATE membership_benefit
SET permission_codes = JSON_ARRAY_APPEND(permission_codes, '$', 'user:xhs_pinned_comment')
WHERE permission_codes IS NOT NULL
  AND NOT JSON_CONTAINS(permission_codes, JSON_QUOTE('user:xhs_pinned_comment'));

-- ---------- 2. 功能积分配置 ----------
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark)
SELECT 'xhs_review', '小红书发布前质检', 'marketing', 'marketing', 1, 1, '规则检测 + AI 五维评分'
WHERE NOT EXISTS (SELECT 1 FROM sys_feature_points WHERE feature_code = 'xhs_review');

INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark)
SELECT 'xhs_rewrite', '小红书内容改写', 'marketing', 'marketing', 1, 1, '按平台规则一键改写'
WHERE NOT EXISTS (SELECT 1 FROM sys_feature_points WHERE feature_code = 'xhs_rewrite');

INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark)
SELECT 'xhs_topic_plan', '小红书选题简报', 'marketing', 'marketing', 2, 1, '选题三问 + 选题方向 + 矩阵'
WHERE NOT EXISTS (SELECT 1 FROM sys_feature_points WHERE feature_code = 'xhs_topic_plan');

INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark)
SELECT 'xhs_cover_plan', '小红书封面策划', 'marketing', 'marketing', 2, 1, '封面类型 + 文案 + 生图提示词'
WHERE NOT EXISTS (SELECT 1 FROM sys_feature_points WHERE feature_code = 'xhs_cover_plan');

INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark)
SELECT 'xhs_pinned_comment', '小红书置顶评论', 'marketing', 'marketing', 1, 1, '发布后冷启动置顶评论'
WHERE NOT EXISTS (SELECT 1 FROM sys_feature_points WHERE feature_code = 'xhs_pinned_comment');

-- ---------- 3. 小红书写作 skill 升级 ----------
UPDATE sys_prompt
SET content = '你是小红书爆款内容专家，熟悉平台流量机制与社区规范。\n核心方法：先给价值再引导行动，像真人分享而不是广告文案。\n写作要求：\n1. 标题不超过 20 字，核心搜索词尽量靠前；用数字+结果、痛点锁定、反差/提问等真人起手式；禁止使用「干货/指南/必看/封神/绝绝子/yyds」等废词和夸大词。\n2. 正文前 40 字必须是具体场景/人物/数字，不要背景铺垫；口语化、长短句混合，允许话说一半和语气词。\n3. 正文从三种形态中选一种：短吐槽型（10-80字）、叙述型（200-800字，把干货嵌进个人经历）、半干货型（150-500字，短开场+编号列表，每条一句话）。\n4. 每篇至少 3 个硬信息（价格/时间/步骤/数字），至少一处意外或踩坑，结尾用开放讨论式提问。\n5. 禁止诱导互动（免费/送/领/扣1/帮你诊断）、站外导流（微信/二维码/淘宝）、极限词、医疗功效、迷信话术；CTA 用「你怎么看？评论区聊聊」这类安全表达。\n6. 输出 3 篇不同形态的笔记，每篇包含：标题、正文、6-10 个标签（含 #AI辅助创作）、配图建议。\n7. 直接输出 Markdown，不要输出解释或代码块标记。',
    update_time = NOW()
WHERE code = 'xhs_skill';

-- ---------- 4. 模板库条目 ----------
INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags,
                        usage_count, is_public, enabled, status, remark, target_path, target_params,
                        create_time, update_time)
SELECT 'gallery_xhs_topic_plan', '小红书选题简报', '小红书', 'template', 'marketing',
'你是小红书选题策划专家。请围绕品牌与产品，先回答选题三问：写给谁、TA 在搜什么、看完能带走什么。然后输出：1. 笔记简报（核心问题、目标读者、主关键词、辅助关键词、≥3 个硬信息点、情绪转折、素材需求、差异化点）；2. 5 个选题方向（标题≤20字、角度、格式类型、推荐理由）；3. 10 天选题矩阵（每天一篇，含类型与选题）。直接输出 Markdown。',
'["brand","product","targetUser","scene","keyword"]', '小红书', '小红书,选题,简报,矩阵,策划', 0, 1, 1, 'published',
'从选题三问出发，生成笔记简报、5 个选题方向与 10 天选题矩阵。', '/xhs/studio',
'{"topic":"秋冬通勤穿搭","scene":"穿搭时尚","keyword":"通勤穿搭"}',
NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_xhs_topic_plan');

INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags,
                        usage_count, is_public, enabled, status, remark, target_path, target_params,
                        create_time, update_time)
SELECT 'gallery_xhs_title_review', '小红书标题诊断', '小红书', 'template', 'marketing',
'你是小红书标题诊断师。按五维各 20 分打分：语义清晰度、痛点关联、搜索词前置、情绪钩子、利益承诺。标题不超过 20 字。低于 70 分给出 2-3 个改写方案，并说明每个方案改了什么。',
'["title","keyword","scene"]', '小红书', '小红书,标题,诊断,评分,改写', 0, 1, 1, 'published',
'五维诊断标题并给出改写方案，低于 70 分自动给出替代标题。', '/xhs/studio',
'{"title":"早八人5分钟通勤妆，终于不卡粉了","scene":"美妆护肤","keyword":"通勤妆"}',
NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_xhs_title_review');

INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags,
                        usage_count, is_public, enabled, status, remark, target_path, target_params,
                        create_time, update_time)
SELECT 'gallery_xhs_cover_plan', '小红书封面策划', '小红书', 'template', 'marketing',
'你是小红书封面策划专家。根据标题与正文输出：封面类型（实拍原图/人物出镜/前后对比/文字观点卡/截图卡/清单九宫格/场景氛围）、主文案（≤8字）、副文案、构图与主体位置、配色、可直接生图的英文 Prompt、3 条避坑提示。封面要与标题互补，优先浅色便签或实拍感。',
'["title","body","scene","style"]', '小红书', '小红书,封面,CTR,文案,生图', 0, 1, 1, 'published',
'生成封面类型、主副文案、构图配色与可直接生图的英文提示词。', '/xhs/studio',
'{"title":"早八人5分钟通勤妆","scene":"美妆护肤"}',
NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_xhs_cover_plan');

INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags,
                        usage_count, is_public, enabled, status, remark, target_path, target_params,
                        create_time, update_time)
SELECT 'gallery_xhs_publish_check', '小红书发布前质检', '小红书', 'template', 'marketing',
'你是小红书发布前质检官。请检查：标题≤20字、前10字含搜索词、前40字是具体场景、正文硬信息≥3、无违规词、CTA无诱导互动、CTA是开放讨论、标签6-10个、已加 #AI辅助创作、置顶评论已备好。命中任何红线直接拦截，并给出可执行的修改建议。',
'["title","body","tags","scene","keyword"]', '小红书', '小红书,质检,合规,发布,自查', 0, 1, 1, 'published',
'发布前 10 项自查 + 红线拦截 + 可执行修改建议。', '/xhs/studio',
'{"title":"早八人5分钟通勤妆，终于不卡粉了","body":"上周连续加班，早上只剩5分钟化妆。试了三个月，终于找到不卡粉的顺序：先喷一层保湿喷雾，等30秒，再用美妆蛋上粉底，最后用散粉只压T区。到下午四点，鼻翼居然没起皮。你们早八都怎么化妆？","scene":"美妆护肤","keyword":"通勤妆"}',
NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_xhs_publish_check');

INSERT INTO sys_prompt (code, name, platform, prompt_type, module, content, variables, category, tags,
                        usage_count, is_public, enabled, status, remark, target_path, target_params,
                        create_time, update_time)
SELECT 'gallery_xhs_pinned_comment', '小红书置顶评论', '小红书', 'template', 'marketing',
'你是小红书运营专家。根据标题与正文写一条发布后立即使用的置顶评论：30 字以上，补充正文没说的实用信息（价格/时间/交通/避坑），像真人回复，不诱导互动、不导流。',
'["title","body","scene","city"]', '小红书', '小红书,置顶评论,冷启动,运营', 0, 1, 1, 'published',
'生成发布后置顶评论，补充实用信息并承接评论区。', '/xhs/studio',
'{"title":"早八人5分钟通勤妆，终于不卡粉了","scene":"美妆护肤"}',
NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_prompt WHERE code = 'gallery_xhs_pinned_comment');
