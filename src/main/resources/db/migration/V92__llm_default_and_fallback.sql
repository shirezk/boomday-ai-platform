-- ============================================================
-- V92__llm_default_and_fallback.sql
-- 统一默认大模型与失败降级策略
-- 1. 确保 deepseek-v4-flash 启用
-- 2. 所有已启用文本模型失败后自动降级到 flash
-- 3. flash 自身失败后降级到 deepseek-chat（备用模型）
-- 4. 所有会员等级默认包含 flash，避免前端出现「无可用模型」
-- 幂等：重复执行不会产生重复授权
-- ============================================================

-- ---------- 1. 确保默认模型启用 ----------
UPDATE sys_llm_model SET enabled = 1 WHERE code = 'deepseek-v4-flash';

-- ---------- 2. 其他文本模型自动降级到 flash ----------
UPDATE sys_llm_model m
JOIN sys_llm_model f ON f.code = 'deepseek-v4-flash' AND f.enabled = 1
SET m.auto_fallback = 1,
    m.fallback_model_id = f.id
WHERE m.model_type = 'text'
  AND m.enabled = 1
  AND m.id <> f.id;

-- ---------- 3. flash 自身降级到备用模型 ----------
UPDATE sys_llm_model m
JOIN sys_llm_model f ON f.code = 'deepseek-chat' AND f.enabled = 1
SET m.auto_fallback = 1,
    m.fallback_model_id = f.id
WHERE m.code = 'deepseek-v4-flash';

-- ---------- 4. 所有会员等级默认包含 flash ----------
UPDATE membership_benefit mb
JOIN sys_llm_model f ON f.code = 'deepseek-v4-flash' AND f.enabled = 1
SET mb.model_ids = JSON_ARRAY_APPEND(mb.model_ids, '$', f.id)
WHERE mb.model_ids IS NOT NULL
  AND JSON_VALID(mb.model_ids)
  AND NOT JSON_CONTAINS(mb.model_ids, CAST(f.id AS JSON))
  AND NOT JSON_CONTAINS(mb.model_ids, JSON_QUOTE(CAST(f.id AS CHAR)));
