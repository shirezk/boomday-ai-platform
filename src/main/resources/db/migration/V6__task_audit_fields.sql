-- V6: gen_task 表新增审计字段
ALTER TABLE gen_task ADD COLUMN llm_model VARCHAR(100) NULL COMMENT '使用的大模型编码';
ALTER TABLE gen_task ADD COLUMN user_prompt TEXT NULL COMMENT '用户自定义提示词';
ALTER TABLE gen_task ADD COLUMN image_prompt TEXT NULL COMMENT 'AI图片生成提示词';
ALTER TABLE gen_task ADD COLUMN full_prompt MEDIUMTEXT NULL COMMENT '完整Prompt(system+user拼接)';
ALTER TABLE gen_task ADD COLUMN prompt_tokens INT NULL COMMENT '输入Token数';
ALTER TABLE gen_task ADD COLUMN completion_tokens INT NULL COMMENT '输出Token数';
ALTER TABLE gen_task ADD COLUMN total_tokens INT NULL COMMENT '总Token数';
