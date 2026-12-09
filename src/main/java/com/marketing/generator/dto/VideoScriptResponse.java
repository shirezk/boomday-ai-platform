package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "视频分镜脚本响应")
public class VideoScriptResponse {

    @Schema(description = "任务ID")
    private Long taskId;

    @Schema(description = "脚本标题")
    private String title;

    @Schema(description = "脚本描述")
    private String description;

    @Schema(description = "统一角色设定(所有分镜共享,确保人物形象一致)")
    private String characterSetting;

    @Schema(description = "总时长(秒)")
    private Integer totalDuration;

    @Schema(description = "使用的模型ID")
    private Long modelId;

    @Schema(description = "模型名称")
    private String modelName;

    @Schema(description = "模型时长限制")
    private Integer modelDuration;

    @Schema(description = "预计积分消耗")
    private Integer estimatedPoints;

    @Schema(description = "视频参数配置(所有分镜统一使用)")
    private VideoParams videoParams;

    @Schema(description = "分镜列表")
    private List<Shot> shots;

    @Data
    @Schema(description = "视频生成参数(所有分镜统一使用)")
    public static class VideoParams {
        @Schema(description = "视频画质 speed/quality")
        private String quality;

        @Schema(description = "视频帧率 30/60")
        private Integer fps;

        @Schema(description = "视频分辨率(如 1920x1080)")
        private String size;

        @Schema(description = "是否生成AI音效")
        private Boolean withAudio;
    }

    @Data
    @Schema(description = "分镜")
    public static class Shot {
        @Schema(description = "分镜ID")
        private String shotId;

        @Schema(description = "分镜编号")
        private Integer number;

        @Schema(description = "时长(秒)")
        private Integer duration;

        @Schema(description = "场景类型")
        private String scene;

        @Schema(description = "光影描述")
        private String lighting;

        @Schema(description = "人物描述")
        private String characters;

        @Schema(description = "物品描述")
        private String objects;

        @Schema(description = "是否商品出镜")
        private Boolean productFocus;

        @Schema(description = "该镜头展示的商品细节")
        private String productDetail;

        @Schema(description = "背景描述")
        private String background;

        @Schema(description = "动作描述")
        private String action;

        @Schema(description = "口播文案")
        private String narration;

        @Schema(description = "字幕")
        private String subtitle;

        @Schema(description = "AI生图提示词")
        private String imagePrompt;

        @Schema(description = "预览图片URL")
        private String previewImageUrl;

        @Schema(description = "生成状态: pending/generating/done/failed")
        private String status;

        @Schema(description = "视频URL")
        private String videoUrl;
    }
}
