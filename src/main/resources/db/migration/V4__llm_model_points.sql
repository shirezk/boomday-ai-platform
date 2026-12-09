-- V4: LLM 模型配置 + 积分系统 + 用户-模型分配

CREATE TABLE sys_llm_model (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    code        VARCHAR(64)  NOT NULL                COMMENT '模型编码(唯一)',
    name        VARCHAR(128) NOT NULL                COMMENT '模型名称',
    provider    VARCHAR(64)  NOT NULL                COMMENT 'API Key provider(deepseek/minimax_llm等)',
    model_name  VARCHAR(128) NOT NULL                COMMENT '实际模型名(传给API的值)',
    endpoint    VARCHAR(255)          DEFAULT NULL   COMMENT 'API端点URL(可空,空则用客户端默认)',
    points_cost INT          NOT NULL DEFAULT 1      COMMENT '积分消耗',
    enabled     TINYINT      NOT NULL DEFAULT 1      COMMENT '是否启用: 1启用 0禁用',
    sort_order  INT          NOT NULL DEFAULT 0      COMMENT '排序',
    remark      VARCHAR(255)          DEFAULT NULL   COMMENT '备注',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_llm_model_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LLM大模型配置表';

CREATE TABLE sys_user_llm (
    id           BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id      BIGINT   NOT NULL                COMMENT '用户ID',
    llm_model_id BIGINT   NOT NULL                COMMENT 'LLM模型ID',
    create_time  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_llm (user_id, llm_model_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户-LLM模型分配表';

CREATE TABLE sys_points_log (
    id             BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id        BIGINT      NOT NULL                COMMENT '用户ID',
    change_amount  INT         NOT NULL                COMMENT '变动金额(正=充值,负=消耗)',
    balance_after  INT         NOT NULL                COMMENT '变动后余额',
    type           VARCHAR(32) NOT NULL                COMMENT '类型: recharge/consume',
    ref_task_id    BIGINT               DEFAULT NULL   COMMENT '关联任务ID(消耗时)',
    ref_llm_model  VARCHAR(64)          DEFAULT NULL   COMMENT '关联模型编码(消耗时)',
    remark         VARCHAR(255)         DEFAULT NULL   COMMENT '备注',
    create_time    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_points_log_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='积分变动流水表';

ALTER TABLE sys_user ADD COLUMN points INT NOT NULL DEFAULT 0 COMMENT '积分余额';

INSERT INTO sys_llm_model (code, name, provider, model_name, points_cost, sort_order, remark) VALUES
('deepseek-v4-flash', 'DeepSeek V4 Flash', 'deepseek', 'deepseek-v4-flash', 1, 1, 'DeepSeek快速模型,适合短文案'),
('deepseek-v4-pro', 'DeepSeek V4 Pro', 'deepseek', 'deepseek-v4-pro', 3, 2, 'DeepSeek专业模型,适合长文/深度内容'),
('abab6.5s-chat', 'MiniMax abab6.5s', 'minimax_llm', 'abab6.5s-chat', 2, 3, 'MiniMax对话模型,适合数字人/配图提示词');
