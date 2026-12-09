package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("media_asset")
public class MediaAsset {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    @Schema(description = "B4 所属工作空间")
    private Long workspaceId;

    private String storageType;

    private String objectKey;

    @Schema(description = "B4 缩略图对象key")
    private String thumbnailKey;

    @Schema(description = "B4 缩略图访问URL")
    private String thumbnailUrl;

    private String originalName;

    private String contentType;

    private Long sizeBytes;

    private String url;

    private LocalDateTime expiresAt;

    private String status;

    @Schema(description = "资产类型: image/video/audio/cover")
    private String assetType;

    @Schema(description = "来源生成任务ID")
    private Long sourceTaskId;

    @Schema(description = "标签，逗号分隔")
    private String tags;

    @Schema(description = "软删除时间")
    private LocalDateTime deletedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
