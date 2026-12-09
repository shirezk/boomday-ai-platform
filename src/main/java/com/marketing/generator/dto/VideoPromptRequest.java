package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "视频提示词优化请求")
public class VideoPromptRequest {

    @Schema(description = "用户输入的原始描述", example = "海边日落")
    private String prompt;

    @Schema(description = "视频场景类型: product/product_show/price_compare/promotion/custom",
            example = "custom")
    private String sceneType;

    @Schema(description = "情绪基调: 热情专业/温馨治愈/科技感/活力青春 等", example = "温馨治愈")
    private String emotionTone;

    @Schema(description = "主体描述(可选): 角色/产品/场景等", example = "一位年轻女性在海边散步")
    private String subject;

    @Schema(description = "画面比例(可选): 16:9/9:16/1:1/4:3", example = "16:9")
    private String aspectRatio;
}
