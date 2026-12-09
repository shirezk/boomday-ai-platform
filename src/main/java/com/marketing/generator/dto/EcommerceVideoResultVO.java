package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "电商视频脚本生成结果")
public class EcommerceVideoResultVO {

    @Schema(description = "商品名称")
    private String productName;

    @Schema(description = "目标人群")
    private String targetAudience;

    @Schema(description = "核心痛点")
    private String painPoint;

    @Schema(description = "视频风格")
    private String videoStyle;

    @Schema(description = "视频时长(秒)")
    private Integer duration;

    @Schema(description = "脚本标题")
    private String title;

    @Schema(description = "完整脚本(Markdown格式,含三幕结构: 痛点切入/产品展示/痛点解决)")
    private String script;

    @Schema(description = "视频提示词(英文,适配MiniMax/CogVideoX)")
    private String videoPrompt;

    @Schema(description = "镜头设计建议")
    private List<String> shotSuggestions;

    @Schema(description = "后期优化建议: 字幕/音乐/音效")
    private String postProduction;
}
