package com.marketing.generator.dto;

import lombok.Data;

/**
 * 分镜脚本生成时透传的商品信息（商品视频模式）。
 */
@Data
public class VideoProductBrief {

    private String name;

    private String sellingPoints;

    private String description;

    /** 商品图数量（脚本模型看不到图片，仅用于提示生成参考图相关镜头） */
    private Integer imageCount;

    public boolean hasContent() {
        return (name != null && !name.isBlank())
                || (sellingPoints != null && !sellingPoints.isBlank())
                || (description != null && !description.isBlank())
                || (imageCount != null && imageCount > 0);
    }
}
