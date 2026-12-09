package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

public class EcommerceWorkflowDTO {

    // 商品套图请求
    @Data
    @Schema(description = "商品套图生成请求")
    public static class ProductSetRequest {
        @Schema(description = "商品图(base64数组,1-3张)", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<String> images;
        @Schema(description = "商品名称(可选，用于补充视觉摘要)")
        private String productName;
        @Schema(description = "已知商品属性(可选，如颜色/材质/规格，用于补充视觉摘要)")
        private String productAttributes;
        @Schema(description = "目标平台: 淘宝/天猫/1688/京东/亚马逊/速卖通/Shopee/小红书/抖音")
        private String targetPlatform;
        @Schema(description = "目标市场: 中国/北美/欧洲/东南亚等")
        private String targetMarket;
        @Schema(description = "输出语言: 中文/英文等")
        private String language;
        @Schema(description = "输出比例: 1:1/3:4/4:3/16:9")
        private String aspectRatio;
        @Schema(description = "商品卖点(可选)")
        private String sellingPoints;
        @Schema(description = "LLM模型编码")
        private String llmModelCode;
        @Schema(description = "图片生成模型编码")
        private String imageModelCode;
    }

    // A+详情请求
    @Data
    @Schema(description = "A+详情生成请求")
    public static class AplusDetailRequest {
        private List<String> images;
        private String title;
        private String sellingPoints;
        private String brand;
        @Schema(description = "模块类型数组: brand_story/scene_application/comparison/feature_analysis")
        private List<String> modules;
        private String llmModelCode;
        private String imageModelCode;
    }

    // 服饰穿搭请求
    @Data
    @Schema(description = "服饰穿搭生成请求")
    public static class WearingRequest {
        private List<String> images;
        @Schema(description = "商品类型: clothing/jewelry/bag/hat/shoe/other")
        private String productType;
        @Schema(description = "模特性别: male/female")
        private String modelGender;
        @Schema(description = "年龄段: young/middle/elder")
        private String modelAge;
        @Schema(description = "发型描述")
        private String modelHair;
        @Schema(description = "肤色: fair/wheat/dark")
        private String modelSkin;
        @Schema(description = "场景: indoor/outdoor/studio")
        private String scene;
        private String llmModelCode;
        private String imageModelCode;
    }

    // 爆款图复刻请求
    @Data
    @Schema(description = "爆款图复刻生成请求")
    public static class HitReplicaRequest {
        @Schema(description = "爆款参考图(base64)")
        private String referenceImage;
        @Schema(description = "商品图(base64)")
        private String productImage;
        @Schema(description = "复刻维度数组: lighting/composition/color/decoration/copy")
        private List<String> replicaDimensions;
        private String llmModelCode;
        private String imageModelCode;
    }

    // AI帮写卖点请求
    @Data
    @Schema(description = "AI帮写卖点请求")
    public static class AiWriteSellingPointsRequest {
        private List<String> images;
        @Schema(description = "商品名称(可选)")
        private String productName;
        @Schema(description = "目标平台(可选)")
        private String targetPlatform;
        @Schema(description = "计费功能码(可选,默认商品套图)")
        private String featureCode;
        private String llmModelCode;
    }

    // 电商详情页模块项
    @Data
    @Schema(description = "详情页模块项")
    public static class DetailPageModule {
        @Schema(description = "模块类型,如 hero_main/selling_point/usage_scene")
        private String type;
        @Schema(description = "该模块生成张数,1-8")
        private Integer count;
    }

    // 电商详情页请求
    @Data
    @Schema(description = "电商详情页生成请求")
    public static class DetailPageRequest {
        @Schema(description = "商品多视角图(base64数组,1-10张)")
        private List<String> images;
        @Schema(description = "商品名称(可选)")
        private String productName;
        @Schema(description = "品牌名称(可选)")
        private String brandName;
        @Schema(description = "商品卖点&要求(必填)")
        private String sellingPoints;
        @Schema(description = "设计额外要求(可选)")
        private String designNotes;
        @Schema(description = "规避内容要求(可选)")
        private String avoidContent;
        @Schema(description = "包含模块(至少1个)")
        private List<DetailPageModule> modules;
        @Schema(description = "风格库编码数组")
        private List<String> styleCodes;
        @Schema(description = "自定义风格描述(最多2条)")
        private List<String> customStyles;
        @Schema(description = "生成比例,默认3:4")
        private String aspectRatio;
        @Schema(description = "分辨率: 1K/2K")
        private String resolution;
        @Schema(description = "适用人群")
        private Boolean audienceFit;
        @Schema(description = "无文字")
        private Boolean noText;
        @Schema(description = "不出现人物")
        private Boolean noPeople;
        @Schema(description = "不显示功效")
        private Boolean noEfficacy;
        private String llmModelCode;
        private String imageModelCode;
    }

    // 商品换背景请求
    @Data
    @Schema(description = "商品换背景生成请求")
    public static class ChangeBgRequest {
        @Schema(description = "商品图(base64)")
        private String image;
        @Schema(description = "预设场景编码: solid/home/outdoor/kitchen/office/festival/studio")
        private String scene;
        @Schema(description = "自定义场景描述(可选,填写后优先使用)")
        private String customScene;
        @Schema(description = "生成比例,默认1:1")
        private String aspectRatio;
        @Schema(description = "生成张数,1-6,默认4")
        private Integer count;
        private String imageModelCode;
    }

    // 商品白底图请求
    @Data
    @Schema(description = "商品白底图生成请求")
    public static class WhiteBgRequest {
        @Schema(description = "商品图(base64数组,1-10张)")
        private List<String> images;
        private String imageModelCode;
    }

    // 商品多视角图请求
    @Data
    @Schema(description = "商品多视角图生成请求")
    public static class MultiViewRequest {
        @Schema(description = "商品图(base64)")
        private String image;
        @Schema(description = "视角编码数组: front/back/left/right/top/angle45/low45/detail")
        private List<String> views;
        @Schema(description = "生成比例,默认1:1")
        private String aspectRatio;
        private String imageModelCode;
    }

    // 工作流响应
    @Data
    @Schema(description = "电商工作流响应")
    public static class WorkflowResponse {
        private Long taskId;
        private String taskType;
        private String status;
        private List<ShotResult> shots;
    }

    @Data
    @Schema(description = "单个生成结果")
    public static class ShotResult {
        private String shotId;
        private String type;  // main/white_bg/scene/detail/selling_point/module/wearing/replica
        private String title;
        private String content;  // 文案内容
        private String imageUrl;
        private String status;  // pending/generating/done/failed
        private String errorMsg;
    }

    // 风格特征分析结果(爆款复刻用)
    @Data
    @Schema(description = "风格特征分析结果")
    public static class StyleAnalysisResult {
        private List<String> lightingTags;
        private List<String> compositionTags;
        private List<String> colorTags;
        private List<String> decorationTags;
        private List<String> copyTags;
        private String summary;
    }
}
