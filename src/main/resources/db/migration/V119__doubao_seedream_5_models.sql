-- ============================================================
-- V119__doubao_seedream_5_models.sql
-- 接入火山方舟 Doubao-Seedream-5.0-pro / flash 图片生成模型
--
-- 接口：POST https://ark.cn-beijing.volces.com/api/v3/images/generations
-- 鉴权：Authorization: Bearer <ARK_API_KEY>（长效 Key，cn-beijing 区域）
-- Provider：volcengine（与图片客户端 VolcArkImageClient 保持一致）
--
-- 说明：
--   1. 两个模型均单次只生成一张图，不支持 sequential_image_generation；
--   2. 官方输出价：pro 0.30 元/张、flash 0.12 元/张（1 元 = 100 积分）；
--   3. 积分按 1.5K 档（约 236 万像素）设置，未采用 2K 以避开更高计价档；
--   4. 需在方舟控制台「开通管理」开通两个模型，并在后台「API密钥」
--      新增 provider=volcengine 的启用 Key 后才可调用。
-- 幂等：INSERT ... ON DUPLICATE KEY UPDATE（uk_llm_model_code）
-- ============================================================

INSERT INTO sys_llm_model
(code, name, provider, vendor_name, model_name, model_type, model_subtype,
 endpoint, points_cost, enabled, sort_order, remark)
VALUES
('doubao-seedream-5-0-pro', 'Doubao Seedream 5.0 Pro', 'volcengine', '火山引擎',
 'doubao-seedream-5-0-pro-260628', 'image', 'text2image',
 'https://ark.cn-beijing.volces.com/api/v3/images/generations', 30, 1, 20,
 'Seedream 5.0 Pro：画质优先，1K/1.5K/2K，支持交互编辑与图层拆分；官方 0.30 元/张'),
('doubao-seedream-5-0-flash', 'Doubao Seedream 5.0 Flash', 'volcengine', '火山引擎',
 'doubao-seedream-5-0-flash-260915', 'image', 'text2image',
 'https://ark.cn-beijing.volces.com/api/v3/images/generations', 12, 1, 21,
 'Seedream 5.0 Flash：速度与成本优先，1K/1.5K/2K；官方 0.12 元/张')
ON DUPLICATE KEY UPDATE
 name = VALUES(name),
 provider = VALUES(provider),
 vendor_name = VALUES(vendor_name),
 model_name = VALUES(model_name),
 model_type = VALUES(model_type),
 model_subtype = VALUES(model_subtype),
 endpoint = VALUES(endpoint),
 points_cost = VALUES(points_cost),
 enabled = VALUES(enabled),
 sort_order = VALUES(sort_order),
 remark = VALUES(remark);
