-- ============================================================
-- V21__voice_models_table.sql
-- 语音数字人模块-音色库表
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

-- ----------------------------
-- 音色库表
-- ----------------------------
CREATE TABLE IF NOT EXISTS voice_models (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    name             VARCHAR(128) NOT NULL                COMMENT '音色名称',
    provider         VARCHAR(32)  NOT NULL DEFAULT 'mimo'  COMMENT '提供商: mimo/alibaba/tencent',
    voice_id         VARCHAR(128) NOT NULL                COMMENT '提供商对应的音色ID',
    gender           VARCHAR(16)  NOT NULL DEFAULT 'neutral' COMMENT '性别: male/female/neutral',
    language         VARCHAR(16)  NOT NULL DEFAULT 'zh'   COMMENT '语言: zh/en/mixed',
    description      VARCHAR(500)          DEFAULT NULL   COMMENT '音色描述',
    sample_audio_url VARCHAR(500)          DEFAULT NULL   COMMENT '试听音频URL',
    is_recommended  TINYINT      NOT NULL DEFAULT 0      COMMENT '是否推荐: 0否 1是',
    sort_order       INT          NOT NULL DEFAULT 0      COMMENT '排序(asc)',
    enabled          TINYINT      NOT NULL DEFAULT 1      COMMENT '是否启用: 1启用 0禁用',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_provider (provider),
    KEY idx_enabled (enabled),
    KEY idx_is_recommended (is_recommended),
    UNIQUE KEY uk_voice_id_provider (voice_id, provider)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='语音音色库表';

-- ----------------------------
-- 默认音色数据
-- ----------------------------
INSERT INTO voice_models (name, provider, voice_id, gender, language, description, sample_audio_url, is_recommended, sort_order, enabled) VALUES
('晓晓女声',     'mimo',    'mimo-female-xiaoxiao', 'female',  'zh',    '温柔亲切的年轻女声，适合客服与种草讲解',          '/files/voice/sample/xiaoxiao.mp3',  1, 1, 1),
('小米男声',     'mimo',    'mimo-male-xiaomi',      'male',    'zh',    '沉稳清晰的男声，适合科技产品讲解与新闻播报',      '/files/voice/sample/xiaomi.mp3',    1, 2, 1),
('温柔女声',     'alibaba', 'ali-female-gentle',     'female',  'zh',    '柔和舒缓的女声，适合情感类内容与睡前故事',        '/files/voice/sample/gentle.mp3',   0, 3, 1),
('沉稳男声',     'tencent', 'tx-male-calm',          'male',    'zh',    '低沉磁性的男声，适合纪录片配音与品牌广告',        '/files/voice/sample/calm.mp3',     0, 4, 1),
('英语女声',     'alibaba', 'ali-female-en',         'female',  'en',    '标准美式英语女声，适合海外推广内容',              '/files/voice/sample/en-female.mp3', 0, 5, 1),
('活泼女声',     'tencent', 'tx-female-lively',      'female',  'mixed', '活泼俏皮的女声，适合短视频口播与娱乐内容',        '/files/voice/sample/lively.mp3',   0, 6, 1);
