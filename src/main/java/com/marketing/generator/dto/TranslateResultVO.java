package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "翻译结果")
public class TranslateResultVO {

    @Schema(description = "原文")
    private String originalText;

    @Schema(description = "译文")
    private String translatedText;

    @Schema(description = "检测到的源语言代码")
    private String detectedLang;

    @Schema(description = "备选译文列表")
    private List<String> alternatives;

    @Schema(description = "本次消耗积分")
    private Integer pointsCost;
}
