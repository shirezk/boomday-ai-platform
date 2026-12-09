-- ============================================================
-- V22__membership_tables.sql
-- 商业化体系升级：会员等级配置、积分充值套餐、充值/会员订单
-- 引擎: InnoDB  字符集: utf8mb4_unicode_ci
-- ============================================================

-- ----------------------------
-- 1. 会员等级配置表 memberships
-- ----------------------------
CREATE TABLE IF NOT EXISTS memberships (
    id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    level           TINYINT       NOT NULL                COMMENT '会员等级: 1=免费 2=专业 3=企业',
    name            VARCHAR(64)   NOT NULL                COMMENT '等级名称',
    description     VARCHAR(500)           DEFAULT NULL   COMMENT '等级描述',
    monthly_credits INT           NOT NULL DEFAULT 0      COMMENT '月度积分额度',
    features        JSON                   DEFAULT NULL   COMMENT '功能权限列表(JSON数组)',
    discount        DECIMAL(4,2)  NOT NULL DEFAULT 1.00   COMMENT '积分消耗折扣(0.8=8折)',
    price_monthly   DECIMAL(10,2) NOT NULL DEFAULT 0.00   COMMENT '月费(元)',
    price_yearly    DECIMAL(10,2) NOT NULL DEFAULT 0.00   COMMENT '年费(元)',
    sort_order      INT           NOT NULL DEFAULT 0      COMMENT '排序(升序)',
    enabled         TINYINT       NOT NULL DEFAULT 1      COMMENT '是否启用: 1启用 0禁用',
    create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_memberships_level (level),
    KEY idx_memberships_level (level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='会员等级配置表';

-- ----------------------------
-- 2. 积分充值套餐表 credit_recharge_plans
-- ----------------------------
CREATE TABLE IF NOT EXISTS credit_recharge_plans (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    name        VARCHAR(64)   NOT NULL                COMMENT '套餐名称',
    credits     INT           NOT NULL                COMMENT '积分数量',
    bonus       INT           NOT NULL DEFAULT 0      COMMENT '赠送积分',
    price       DECIMAL(10,2) NOT NULL DEFAULT 0.00   COMMENT '价格(元)',
    sort_order  INT           NOT NULL DEFAULT 0      COMMENT '排序(升序)',
    enabled     TINYINT       NOT NULL DEFAULT 1      COMMENT '是否启用: 1启用 0禁用',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_credit_recharge_plans_enabled (enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='积分充值套餐表';

-- ----------------------------
-- 3. 充值/会员订单表 credit_orders
-- ----------------------------
CREATE TABLE IF NOT EXISTS credit_orders (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    order_no    VARCHAR(64)   NOT NULL                COMMENT '订单号(CR+时间戳+随机数)',
    user_id     BIGINT        NOT NULL                COMMENT '用户ID',
    plan_type   VARCHAR(32)   NOT NULL                COMMENT '套餐类型: recharge=充值 membership=会员',
    plan_id     BIGINT                 DEFAULT NULL   COMMENT '套餐ID',
    plan_name   VARCHAR(128)           DEFAULT NULL   COMMENT '套餐名称(冗余)',
    credits     INT           NOT NULL DEFAULT 0      COMMENT '积分数量',
    amount      DECIMAL(10,2) NOT NULL DEFAULT 0.00   COMMENT '支付金额(元)',
    pay_method  VARCHAR(32)            DEFAULT 'simulated' COMMENT '支付方式(模拟支付)',
    status      VARCHAR(16)   NOT NULL DEFAULT 'pending' COMMENT '状态: pending/paid/cancelled/refunded',
    paid_at     DATETIME               DEFAULT NULL   COMMENT '支付时间',
    expire_at   DATETIME               DEFAULT NULL   COMMENT '会员到期时间(会员订单)',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_credit_orders_no (order_no),
    KEY idx_credit_orders_user (user_id),
    KEY idx_credit_orders_status (status),
    KEY idx_credit_orders_plan_type (plan_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='充值/会员订单表';

-- ----------------------------
-- 4. 默认会员等级配置（免费/专业/企业）
-- ----------------------------
INSERT INTO memberships (level, name, description, monthly_credits, features, discount, price_monthly, price_yearly, sort_order, enabled) VALUES
(1, '免费版', '基础功能，每月赠送100积分', 100,
 JSON_ARRAY('基础内容生成','单平台发布','社区支持'), 1.00, 0.00, 0.00, 1, 1),
(2, '专业版', '专业创作者首选，月度2000积分，享8折', 2000,
 JSON_ARRAY('全平台发布','批量生成','数据分析','优先客服','8折积分优惠'), 0.80, 29.00, 299.00, 2, 1),
(3, '企业版', '团队协作首选，月度10000积分，享6折', 10000,
 JSON_ARRAY('团队协作','API接入','专属客服','定制模型','6折积分优惠','数据分析增强'), 0.60, 99.00, 999.00, 3, 1);

-- ----------------------------
-- 5. 默认积分充值套餐
-- ----------------------------
INSERT INTO credit_recharge_plans (name, credits, bonus, price, sort_order, enabled) VALUES
('入门包',  100, 0,    9.00, 1, 1),
('标准包',  500, 30,  39.00, 2, 1),
('进阶包', 2000, 200, 129.00, 3, 1),
('尊享包', 5000, 800, 299.00, 4, 1);
