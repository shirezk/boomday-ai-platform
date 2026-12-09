package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "视频提示词优化结果")
public class VideoPromptResultVO {

    @Schema(description = "场景类型")
    private String sceneType;

    @Schema(description = "情绪基调")
    private String emotionTone;

    @Schema(description = "中文提示词(遵循 主体+运动+场景+镜头语言+光影+氛围 公式)")
    private String chinesePrompt;

    @Schema(description = "英文提示词(适配 MiniMax H3 / CogVideoX 等视频模型)")
    private String englishPrompt;

    @Schema(description = "分镜说明(可选)")
    private String sceneDesc;

    @Schema(description = "建议时长(秒)")
    private Integer duration;
}
