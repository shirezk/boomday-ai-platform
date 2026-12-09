package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "API密钥分页查询")
public class ApiKeyPageQuery {

    @Schema(description = "页码", example = "1")
    private Long current = 1L;

    @Schema(description = "每页条数", example = "10")
    private Long size = 10L;

    @Schema(description = "供应商标识(可选,取值: deepseek/minimax_llm/zhipu_embedding/minimax_video/minimax_image/zhipu_video)", example = "deepseek")
    private String provider;
}
