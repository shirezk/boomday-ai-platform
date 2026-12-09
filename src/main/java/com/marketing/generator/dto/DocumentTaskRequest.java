package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.Map;

/**
 * 文档任务请求 DTO
 * 适用于文档摘要/提取/改写/翻译、会议纪要生成、PPT大纲生成等场景
 */
@Data
@Schema(description = "文档任务请求")
public class DocumentTaskRequest {

    @Schema(description = "文本内容：文档原文、会议转写文本或PPT主题", example = "请输入需要处理的文本...")
    @NotBlank(message = "文本内容不能为空")
    private String text;

    @Schema(description = "操作类型: summarize/extract/rewrite/translate/summary/todos/generate", example = "summarize")
    private String operation;

    @Schema(description = "图示类型: flowchart/architecture（PPT图示生成使用）", example = "flowchart")
    private String diagramType;

    @Schema(description = "附加参数：提取要点(points)/改写风格(style)/目标语言(targetLanguage)/PPT大纲要求(requirements)/模板(template)等")
    private Map<String, Object> params;
}
