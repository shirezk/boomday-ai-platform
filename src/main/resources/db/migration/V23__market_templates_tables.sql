-- ============================================================
-- V23__market_templates_tables.sql
-- 应用市场模块-模板市场与分类表
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

-- ----------------------------
-- 1. 应用市场模板表 market_templates
-- ----------------------------
CREATE TABLE IF NOT EXISTS market_templates (
    id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    name            VARCHAR(128) NOT NULL                COMMENT '模板名称',
    description     VARCHAR(1000)         DEFAULT NULL   COMMENT '模板描述',
    category        VARCHAR(32)   NOT NULL DEFAULT '其他'  COMMENT '分类: 营销/客服/数据/审核/语音/办公/代码/翻译/其他',
    icon            VARCHAR(64)            DEFAULT NULL   COMMENT '图标(emoji或图标名称)',
    template_config JSON                   DEFAULT NULL   COMMENT '预填参数JSON(含module与params)',
    author          VARCHAR(64)            DEFAULT NULL   COMMENT '作者',
    status          VARCHAR(16)   NOT NULL DEFAULT 'published' COMMENT '状态: draft/pending/published/rejected',
    is_recommended  TINYINT       NOT NULL DEFAULT 0      COMMENT '是否推荐: 0否 1是',
    use_count       INT           NOT NULL DEFAULT 0      COMMENT '使用次数',
    rating          DECIMAL(3,2)  NOT NULL DEFAULT 0.00   COMMENT '评分(0-5)',
    rating_count    INT           NOT NULL DEFAULT 0      COMMENT '评分人数',
    tags            VARCHAR(256)           DEFAULT NULL   COMMENT '标签(逗号分隔)',
    create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_market_tpl_category (category),
    KEY idx_market_tpl_status (status),
    KEY idx_market_tpl_recommended (is_recommended),
    KEY idx_market_tpl_use_count (use_count),
    KEY idx_market_tpl_rating (rating)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='应用市场模板表';

-- ----------------------------
-- 2. 应用市场分类表 market_categories
-- ----------------------------
CREATE TABLE IF NOT EXISTS market_categories (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    name         VARCHAR(64)  NOT NULL                COMMENT '分类名称',
    code         VARCHAR(32)  NOT NULL                COMMENT '分类编码',
    icon         VARCHAR(64)           DEFAULT NULL   COMMENT '分类图标',
    sort_order   INT          NOT NULL DEFAULT 0      COMMENT '排序(升序)',
    enabled      TINYINT      NOT NULL DEFAULT 1      COMMENT '是否启用: 1启用 0禁用',
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_market_cat_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='应用市场分类表';

-- ----------------------------
-- 3. 默认分类数据
-- ----------------------------
INSERT INTO market_categories (name, code, icon, sort_order, enabled) VALUES
('营销', 'marketing', '📢', 1, 1),
('客服', 'service',   '🎧', 2, 1),
('数据', 'data',      '📊', 3, 1),
('审核', 'audit',     '🛡️', 4, 1),
('语音', 'voice',     '🎙️', 5, 1),
('办公', 'office',    '🗂️', 6, 1),
('代码', 'code',      '💻', 7, 1),
('翻译', 'translate', '🌐', 8, 1),
('其他', 'other',     '📦', 9, 1);

-- ----------------------------
-- 4. 示例模板数据(10条，覆盖各分类)
-- ----------------------------
INSERT INTO market_templates (name, description, category, icon, template_config, author, status, is_recommended, use_count, rating, rating_count, tags) VALUES
('小红书爆款种草文案', '专为小红书打造的高转化种草笔记模板，含表情符号与话题标签，支持品牌与热点自定义。', '营销', '📕',
 JSON_OBJECT('module', 'generate', 'params', JSON_OBJECT('platform', 'xiaohongshu', 'topic', '夏季防晒好物推荐', 'brand', '美妆品牌', 'style', '种草')),
 '运营官', 'published', 1, 1280, 4.80, 96, '小红书,种草,文案,爆款'),
('抖音短视频脚本生成器', '一键生成抖音口播脚本，含开场金句、卖点罗列与行动号召，适合带货与口播类内容。', '营销', '🎬',
 JSON_OBJECT('module', 'generate', 'params', JSON_OBJECT('platform', 'douyin', 'topic', '新品发布', 'duration', '60秒', 'style', '带货')),
 '内容组', 'published', 1, 980, 4.60, 72, '抖音,短视频,脚本,带货'),
('公众号长文写作模板', '适合公众号深度长文的写作模板，含引言、正文分段与结语，可自定义主题与字数。', '营销', '📝',
 JSON_OBJECT('module', 'generate', 'params', JSON_OBJECT('platform', 'wechat', 'topic', '行业趋势分析', 'length', '1500字', 'style', '深度')),
 '编辑部', 'published', 0, 540, 4.30, 38, '公众号,长文,写作'),
('智能客服话术模板', '面向客服场景的问答话术模板，涵盖售前咨询、售后处理与投诉安抚，可直接接入对话。', '客服', '🎧',
 JSON_OBJECT('module', 'chatbot', 'params', JSON_OBJECT('scene', '售前咨询', 'tone', '亲切', 'product', '通用商品')),
 '客服中心', 'published', 1, 760, 4.50, 51, '客服,话术,售后,咨询'),
('数据可视化分析报告模板', '生成结构化数据分析报告模板，支持自定义数据源与维度，输出可视化结论建议。', '数据', '📊',
 JSON_OBJECT('module', 'data', 'params', JSON_OBJECT('dataSource', '销售数据', 'dimension', '按月', 'metric', '营收')),
 '数据团队', 'published', 0, 320, 4.20, 24, '数据,分析,报告,可视化'),
('图文内容智能审核模板', '面向图文内容的合规审核模板，支持广告法、敏感词与色情暴力识别，输出风险结论。', '审核', '🛡️',
 JSON_OBJECT('module', 'audit', 'params', JSON_OBJECT('type', 'text', 'rules', '广告法,敏感词', 'strict', 'high')),
 '风控组', 'published', 0, 210, 4.10, 18, '审核,合规,敏感词,广告法'),
('语音合成播报模板', '面向语音合成的播报模板，支持新闻、广告与有声书场景，可自定义音色与语速。', '语音', '🎙️',
 JSON_OBJECT('module', 'voice', 'params', JSON_OBJECT('type', 'tts', 'voiceId', 'mimo-female-xiaoxiao', 'speed', '1.0', 'text', '欢迎使用语音合成服务')),
 '语音组', 'published', 0, 150, 4.00, 12, '语音,TTS,播报,有声书'),
('会议纪要整理模板', '将会议记录整理为结构化纪要，含议题、决议与待办事项，支持自定义会议类型。', '办公', '🗂️',
 JSON_OBJECT('module', 'office', 'params', JSON_OBJECT('type', 'meeting', 'meetingType', '周会', 'attendees', '5人')),
 '行政部', 'published', 0, 280, 4.40, 22, '办公,会议,纪要,整理'),
('代码注释生成模板', '为函数/类自动生成中英文注释，支持多种语言，可自定义注释风格与详细程度。', '代码', '💻',
 JSON_OBJECT('module', 'code', 'params', JSON_OBJECT('language', 'java', 'style', 'javadoc', 'detail', '详细')),
 '研发组', 'published', 0, 190, 4.30, 15, '代码,注释,文档,生成'),
('多语言翻译模板', '支持多语种互译的通用模板，含术语表与风格设置，适合跨境电商与出海内容。', '翻译', '🌐',
 JSON_OBJECT('module', 'translate', 'params', JSON_OBJECT('source', 'zh', 'target', 'en', 'style', '商务', 'glossary', '电商术语')),
 '本地化', 'published', 0, 360, 4.50, 28, '翻译,多语言,出海,跨境');
