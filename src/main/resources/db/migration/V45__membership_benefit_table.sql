-- ============================================================
-- V45__membership_benefit_table.sql
-- unify-membership-model-entitlement Task 1: 会员权益统一配置表
-- 将原 membership_permission + membership_model_type 合并为单表配置
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

-- ----------------------------
-- 1. 会员权益配置表 membership_benefit
-- ----------------------------
CREATE TABLE IF NOT EXISTS membership_benefit (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  level TINYINT NOT NULL COMMENT '会员等级: 1=免费 2=Pro 3=Pro+ 4=Ultra',
  permission_codes JSON NOT NULL COMMENT '功能权限码列表(JSON数组,如["user:voice:tts","aiagent:use"])',
  model_ids JSON NOT NULL COMMENT '可用大模型ID列表(JSON数组,如[1,2,3])',
  discount DECIMAL(4,2) NOT NULL DEFAULT 1.00 COMMENT '积分消耗折扣(1.0=原价 0.8=8折)',
  monthly_credits INT NOT NULL DEFAULT 0 COMMENT '月度积分额度',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用: 1启用 0禁用',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_benefit_level (level),
  KEY idx_benefit_level (level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='会员权益配置表';

-- ----------------------------
-- 2. 预置 4 档默认权益数据
--    (从旧 membership_permission + membership_model_type 迁移合并)
--    model_ids 暂设为空数组, 模型ID 由管理员后台动态配置
-- ----------------------------

-- 免费档(level=1): 基础权限 + text模型类型
INSERT INTO membership_benefit (level, permission_codes, model_ids, discount, monthly_credits, enabled) VALUES
(1, JSON_ARRAY('user:voice:tts'), JSON_ARRAY(), 1.00, 100, 1);

-- Pro档(level=2): 免费 + tts_design + 更多模型类型
INSERT INTO membership_benefit (level, permission_codes, model_ids, discount, monthly_credits, enabled) VALUES
(2, JSON_ARRAY('user:voice:tts','user:voice:tts_design','chatbot:use','data:use'), JSON_ARRAY(), 0.80, 2000, 1);

-- Pro+档(level=3): Pro + tts_clone + image/video 等高级功能
INSERT INTO membership_benefit (level, permission_codes, model_ids, discount, monthly_credits, enabled) VALUES
(3, JSON_ARRAY('user:voice:tts','user:voice:tts_design','user:voice:tts_clone','chatbot:use','data:use','aiagent:use','aitoearn:use'), JSON_ARRAY(), 0.70, 5000, 1);

-- Ultra档(level=4): 全部功能 + 全部模型
INSERT INTO membership_benefit (level, permission_codes, model_ids, discount, monthly_credits, enabled) VALUES
(4, JSON_ARRAY('user:voice:tts','user:voice:tts_design','user:voice:tts_clone','chatbot:use','data:use','aiagent:use','aitoearn:use'), JSON_ARRAY(), 0.60, 10000, 1);

-- ----------------------------
-- 3. 数据迁移: 原 enterprise(level=3) 用户升级为 Ultra(level=4)
--    避免新 4 档体系下权益降级
-- ----------------------------
UPDATE sys_user SET membership_level = 4 WHERE membership_level = 3;

-- ----------------------------
-- 4. 更新 memberships 表预置数据为 4 档
--    先清空旧 3 档, 再插入新 4 档
-- ----------------------------
DELETE FROM memberships;

INSERT INTO memberships (level, name, description, monthly_credits, features, discount, price_monthly, price_yearly, sort_order, enabled) VALUES
(1, '免费版', '基础功能，每月赠送100积分，无折扣', 100, JSON_ARRAY('基础内容生成','单平台发布','社区支持'), 1.00, 0.00, 0.00, 1, 1),
(2, 'Pro', '专业创作者首选，月度2000积分，享8折', 2000, JSON_ARRAY('全平台发布','批量生成','数据分析','优先客服','8折积分优惠'), 0.80, 29.00, 299.00, 2, 1),
(3, 'Pro+', '高级功能，月度5000积分，享7折', 5000, JSON_ARRAY('Pro全部功能','AI Agent','平台账号管理','任务市场','7折积分优惠'), 0.70, 59.00, 599.00, 3, 1),
(4, 'Ultra', '企业团队首选，月度10000积分，享6折', 10000, JSON_ARRAY('Pro+全部功能','API接入','专属客服','定制模型','6折积分优惠'), 0.60, 99.00, 999.00, 4, 1);
