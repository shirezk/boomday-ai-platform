-- ============================================================
-- V57__points_system_refactor.sql
-- 积分系统改造: 按功能编码统一计费 + 用户级模型权限覆盖
-- 1. sys_feature_points 表新增 category 字段并回填
-- 2. 新增 AI创作 / AI营销 / 智能对话 类功能编码
-- 3. 创建 sys_user_model 表(用户-大模型手动授权)
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- 幂等: ALTER ADD COLUMN IF NOT EXISTS / UPDATE 天然幂等 /
--       INSERT ... ON DUPLICATE KEY UPDATE / CREATE TABLE IF NOT EXISTS
-- 依赖: V51(sys_feature_points 表)
-- ============================================================

-- ----------------------------
-- 1. sys_feature_points 新增 category 字段
-- ----------------------------
-- 注: IF NOT EXISTS 需要 MySQL 8.0.16+，为兼容性去掉
ALTER TABLE sys_feature_points ADD COLUMN category VARCHAR(32) DEFAULT NULL COMMENT '功能分类: ai_create/office/voice/code/translate/chatbot/marketing' AFTER module;

-- 回填 category: 已有记录以 module 字段值作为 category
UPDATE sys_feature_points SET category = module WHERE category IS NULL;

-- ----------------------------
-- 2. 新增功能编码 (INSERT ... ON DUPLICATE KEY UPDATE 幂等)
--    module 字段填入对应 category 值
-- ----------------------------

-- AI创作类 (category='ai_create')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('image:generate', 'AI图片生成', 'ai_create', 'ai_create', 5, 1, 'AI图片生成单次消耗'),
('video:generate', 'AI视频生成', 'ai_create', 'ai_create', 20, 1, 'AI视频生成单次消耗'),
('video:agent',    '视频Agent', 'ai_create', 'ai_create', 30, 1, '视频Agent单次消耗'),
('video:script',   '视频脚本生成', 'ai_create', 'ai_create', 5, 1, '视频脚本生成单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- AI营销类 (category='marketing')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('marketing:generate', 'AI营销内容生成', 'marketing', 'marketing', 10, 1, 'AI营销内容生成单次消耗'),
('marketing:publish', 'AI营销内容发布', 'marketing', 'marketing', 5, 1, 'AI营销内容发布单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- 智能对话类 (category='chatbot')
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('chatbot:chat', '智能对话', 'chatbot', 'chatbot', 2, 1, '智能客服对话单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), points_cost = VALUES(points_cost), remark = VALUES(remark);

-- ----------------------------
-- 3. 创建 sys_user_model 表 (用户-大模型手动授权)
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_user_model (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL COMMENT '用户ID',
  model_id BIGINT NOT NULL COMMENT '大模型ID',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_user_model (user_id, model_id),
  KEY idx_user_model_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户-大模型手动授权表';
