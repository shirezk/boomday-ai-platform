package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "积分消耗预估请求")
public class PointsEstimateDTO {

    @Schema(description = "模块: marketing/chatbot 等", example = "marketing")
    private String module;

    @Schema(description = "LLM模型编码", example = "deepseek-chat", requiredMode = Schema.RequiredMode.REQUIRED)
    private String llmModelCode;

    @Schema(description = "图片数量(图片类任务)", example = "4")
    private Integer imageCount;

    @Schema(description = "视频时长(秒, 视频类任务)", example = "60")
    private Integer videoDurationSeconds;

    @Schema(description = "文本长度(字符数, 文本类任务)", example = "1000")
    private Integer textLength;
}
