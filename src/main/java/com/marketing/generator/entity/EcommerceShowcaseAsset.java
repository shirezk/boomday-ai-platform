package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ecommerce_showcase_asset")
@Schema(description = "电商功能示例图资源")
public class EcommerceShowcaseAsset {

    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "场景编码")
    private String sceneCode;

    @Schema(description = "资源键")
    private String assetKey;

    @Schema(description = "图片URL")
    private String imageUrl;

    @Schema(description = "状态: PENDING/GENERATING/READY/FAILED")
    private String status;

    @Schema(description = "失败原因")
    private String errorMsg;

    @Schema(description = "生成使用的图片模型编码")
    private String modelCode;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
