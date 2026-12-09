-- API Key 支持默认标记、轮询权重与月度额度，便于多 Key 成本与故障归因
ALTER TABLE sys_api_key
    ADD COLUMN is_default TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认Key: 1是 0否',
    ADD COLUMN weight INT NOT NULL DEFAULT 1 COMMENT '轮询权重(1-100)',
    ADD COLUMN monthly_quota INT NULL COMMENT '月度调用额度, NULL不限制';
