package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "文本翻译请求")
public class TranslateRequest {

    @Schema(description = "待翻译文本", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "text不能为空")
    private String text;

    @Schema(description = "源语言代码(auto表示自动检测)", example = "auto")
    private String sourceLang = "auto";

    @Schema(description = "目标语言代码", example = "en", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "targetLang不能为空")
    private String targetLang;

    @Schema(description = "翻译风格(formal/colloquial/academic/literary)", example = "formal")
    private String style = "formal";

    @Schema(description = "术语表(可选)：格式为 原文=译文，多项用逗号或换行分隔", example = "AI=人工智能,小红书=Xiaohongshu")
    private String glossary;
}
