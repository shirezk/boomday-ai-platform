package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("brand_asset")
public class BrandAsset {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long brandId;

    private Long userId;

    private String assetType;

    private String name;

    private String url;

    private String metadata;

    private LocalDateTime createdAt;
}
