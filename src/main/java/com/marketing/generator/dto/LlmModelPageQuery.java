package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "LLM大模型分页查询")
public class LlmModelPageQuery {

    @Schema(description = "页码", example = "1")
    private Long current = 1L;

    @Schema(description = "每页条数", example = "10")
    private Long size = 10L;

    @Schema(description = "API Key provider(可选)", example = "deepseek")
    private String provider;

    @Schema(description = "是否启用(可选): 1启用 0禁用", example = "1")
    private Integer enabled;

    @Schema(description = "模型类型(可选): text/tts/asr/voice_clone/voice_design/image/video", example = "text")
    private String modelType;
}
