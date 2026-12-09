package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("video_shot")
@Schema(description = "短视频分镜")
public class VideoShot {

    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "项目ID")
    private Long projectId;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "分镜业务标识")
    private String shotKey;

    @Schema(description = "分镜序号")
    private Integer shotNo;

    @Schema(description = "镜头时长(秒)")
    private Integer duration;

    private String scene;

    private String lighting;

    private String characters;

    private String objects;

    @Schema(description = "该镜头展示的商品细节")
    private String productDetail;

    @Schema(description = "是否商品出镜: 1是 0否")
    private Integer productFocus;

    @Schema(description = "该镜头关键帧使用的商品参考图")
    private String productRefImage;

    @Schema(description = "是否用商品图作为视频首帧: 1是 0否")
    private Integer productFirstFrame;

    private String background;

    private String action;

    @Schema(description = "口播文案")
    private String narration;

    @Schema(description = "字幕")
    private String subtitle;

    @Schema(description = "生图/生视频提示词")
    private String imagePrompt;

    @Schema(description = "关键帧微调提示词")
    private String imageTweakPrompt;

    @Schema(description = "视频微调提示词")
    private String videoTweakPrompt;

    @Schema(description = "关键帧图片URL")
    private String imageUrl;

    @Schema(description = "分镜视频URL")
    private String videoUrl;

    @Schema(description = "分镜封面")
    private String coverUrl;

    @Schema(description = "PENDING/IMAGE_GENERATING/IMAGE_READY/VIDEO_QUEUED/VIDEO_GENERATING/VIDEO_READY/FAILED")
    private String status;

    @Schema(description = "第三方视频任务ID")
    private String thirdPartyTaskId;

    @Schema(description = "关联生成子任务ID")
    private Long genTaskId;

    @Schema(description = "该镜头已扣积分")
    private Integer pointsCost;

    @Schema(description = "错误信息")
    private String errorMsg;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
