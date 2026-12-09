package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "内容生成请求")
public class GenerateRequest {

    @Schema(description = "模块标识, 默认 marketing", example = "marketing")
    private String module = "marketing";

    @Schema(description = "任务类型", example = "content_generate")
    private String taskType;

    @Schema(description = "品牌(可选，为空时按通用品牌生成)", example = "花西子")
    private String brand;

    @Schema(description = "关联品牌ID(可选)")
    private Long brandId;

    @Schema(description = "关联模板ID(可选)")
    private Long templateId;

    @Schema(description = "品牌档案提示词段落(内部使用)", hidden = true)
    private String brandContext;

    @Schema(description = "目标平台", example = "小红书")
    private String platform;

    @Schema(description = "A3 一稿多平台：批量生成目标平台列表（批量接口专用，单平台接口忽略）")
    private List<String> platforms;

    @Schema(description = "频道标识(可选，选择平台后可选频道)")
    private String channel;

    @Schema(description = "热点话题", example = "夏季防晒")
    private String hotTopic;

    @Schema(description = "视频模型", example = "cogvideox")
    private String videoModel;

    @Schema(description = "是否生成配图", example = "false")
    private Boolean withImage = false;

    @Schema(description = "大模型编码", example = "deepseek-v4-pro")
    private String llmModel;

    @Schema(description = "图片生成参数(小红书配图/AI图片生成通用)")
    private ImageGenParams imageParams;

    @Schema(description = "AI图片生成的提示词", example = "a cute cat on the beach")
    private String imagePrompt;

    @Schema(description = "图生图参考图片(base64 data uri 或公网URL), 传入则走图生图")
    private String referenceImage;

    @Schema(description = "用户自定义提示词, 追加到user消息末尾")
    private String userPrompt;

    @Schema(description = "是否联网搜索品牌信息（默认开启）", example = "true")
    private Boolean enableBrandSearch = true;

    @Schema(description = "联网搜索关键词(可选，不传时使用品牌名)", example = "花西子 敏感肌洁面")
    private String searchQuery;

    @Schema(description = "视频时长(秒), 5/10", example = "5")
    private String videoDuration;

    @Schema(description = "视频尺寸比例, 16:9 或 9:16", example = "16:9")
    private String videoAspectRatio;

    @Schema(description = "视频生成模式, t2v文生视频 / i2v图生视频", example = "t2v")
    private String videoMode;

    @Schema(description = "视频画质 speed/quality", example = "speed")
    private String videoQuality;

    @Schema(description = "视频帧率 30/60", example = "30")
    private Integer videoFps;

    @Schema(description = "视频分辨率(如 1920x1080)", example = "1920x1080")
    private String videoSize;

    @Schema(description = "是否生成AI音效", example = "false")
    private Boolean videoWithAudio;

    @Schema(description = "重跑来源任务ID(内部使用)", hidden = true)
    private Long retryOfTaskId;
}
