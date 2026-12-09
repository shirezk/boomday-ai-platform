package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "电商视频脚本生成请求")
public class EcommerceVideoRequest {

    @Schema(description = "商品名称", example = "智能保温杯")
    private String productName;

    @Schema(description = "商品品类: pet/home/beauty/digital/clothing/food/health/other",
            example = "home")
    private String category;

    @Schema(description = "商品价格(可选)", example = "99元")
    private String price;

    @Schema(description = "核心卖点(3-5个, 逗号分隔)", example = "24小时保温,智能显温,食品级材质")
    private String sellingPoints;

    @Schema(description = "目标人群描述", example = "25-35岁都市白领,注重生活品质")
    private String targetAudience;

    @Schema(description = "视频风格: lifestyle/demo/emotion/humor/tech/minimal",
            example = "lifestyle")
    private String videoStyle;

    @Schema(description = "视频时长(秒): 15/30/60", example = "30")
    private Integer duration;

    @Schema(description = "目标平台: 抖音/快手/小红书/淘宝/京东", example = "抖音")
    private String platform;

    @Schema(description = "核心痛点(可选, 不填则AI自动提炼)", example = "传统保温杯不显温,喝水容易烫嘴")
    private String painPoint;
}
