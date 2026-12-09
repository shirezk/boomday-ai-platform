-- V106: 补充生图提示词技能的比例、负面约束与文字规避要求
-- 与 PromptPolicy 中的生图约束保持一致，避免只在代码兜底提示词里生效。
UPDATE sys_prompt
SET content = CONCAT(
        content,
        '\n\n## 补充约束（V101）\n',
        '1. 根据用户要求显式输出画面比例（如 1:1、3:4、9:16、16:9），未指定时使用 1:1。\n',
        '2. 画面中不要出现文字、字幕、水印、二维码或 logo；包装文字以参考图为准，不要要求模型生成文字。\n',
        '3. 负面约束统一追加：blurry, low quality, deformed, distorted text, watermark, logo, extra fingers。\n',
        '4. 商品图改写时，必须保持商品颜色、形状与包装不变，不得自行替换品类或材质。'
    ),
    update_time = CURRENT_TIMESTAMP
WHERE code = 'image_prompt_writer_skill';
