package com.marketing.generator.dto;

import com.marketing.generator.entity.MediaAsset;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "媒体资产卡片信息")
public class MediaAssetVO {

    @Schema(description = "资产ID", example = "1")
    private Long id;

    @Schema(description = "资产类型: image/video/audio/cover", example = "image")
    private String assetType;

    @Schema(description = "访问URL")
    private String url;

    @Schema(description = "缩略图URL")
    private String thumbnailUrl;

    @Schema(description = "原始文件名")
    private String originalName;

    @Schema(description = "MIME类型", example = "image/jpeg")
    private String contentType;

    @Schema(description = "文件大小(字节)")
    private Long sizeBytes;

    @Schema(description = "来源生成任务ID")
    private Long sourceTaskId;

    @Schema(description = "所属工作空间ID")
    private Long workspaceId;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    public static MediaAssetVO from(MediaAsset asset) {
        MediaAssetVO vo = new MediaAssetVO();
        vo.setId(asset.getId());
        vo.setAssetType(asset.getAssetType());
        vo.setUrl(asset.getUrl());
        vo.setThumbnailUrl(asset.getThumbnailUrl());
        vo.setOriginalName(asset.getOriginalName());
        vo.setContentType(asset.getContentType());
        vo.setSizeBytes(asset.getSizeBytes());
        vo.setSourceTaskId(asset.getSourceTaskId());
        vo.setWorkspaceId(asset.getWorkspaceId());
        vo.setCreatedAt(asset.getCreatedAt());
        return vo;
    }
}
