package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "爆款视频对标请求")
public class ViralVideoRequest {

    @Schema(description = "对标视频文案/字幕内容", example = "你知道吗？90%的人都在浪费时间。今天分享3个技巧...")
    private String referenceText;

    @Schema(description = "对标视频标题(可选)", example = "3个小技巧让你工作效率翻倍")
    private String referenceTitle;

    @Schema(description = "用户想创作的核心内容", example = "如何提高工作效率")
    private String userTopic;

    @Schema(description = "目标受众", example = "职场新人")
    private String targetAudience;

    @Schema(description = "希望传递的价值/情感", example = "实用方法,快速上手")
    private String deliverValue;

    @Schema(description = "风格偏好(可选): 接地气/专业/幽默/温情", example = "接地气")
    private String stylePreference;
}
