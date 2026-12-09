-- V69: B1 LLM 成本计量（token 与成本字段）+ 注册 deepseek-chat 模型供智能客服走网关统一调度
-- 1) llm_call_log 增加 token 与成本字段，网关在 ProviderApi 调用后回写
-- 2) 注册 deepseek-chat 模型行（Chatbot 原先直连 DeepSeek，未走 sys_llm_model / 网关 / 计量）

ALTER TABLE llm_call_log
  ADD COLUMN prompt_tokens INT NULL COMMENT '输入token数',
  ADD COLUMN completion_tokens INT NULL COMMENT '输出token数',
  ADD COLUMN total_tokens INT NULL COMMENT '总token数',
  ADD COLUMN cost_amount DECIMAL(18,6) NULL COMMENT '本次调用成本金额',
  ADD COLUMN cost_currency VARCHAR(8) NULL DEFAULT 'CNY' COMMENT '成本币种';

INSERT INTO sys_llm_model (code, name, provider, model_name, price_config, points_cost, enabled, sort_order, remark)
SELECT 'deepseek-chat', 'DeepSeek Chat', 'deepseek', 'deepseek-chat',
       '{"inputPerMillion":1.0,"outputPerMillion":2.0,"currency":"CNY"}',
       2, 1, 5, '智能客服对话模型（走网关统一调度与成本计量）'
WHERE NOT EXISTS (SELECT 1 FROM sys_llm_model WHERE code = 'deepseek-chat');
