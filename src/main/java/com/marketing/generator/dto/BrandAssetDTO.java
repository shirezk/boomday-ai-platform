package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "品牌素材请求")
public class BrandAssetDTO {

    @NotBlank(message = "素材类型不能为空")
    @Schema(description = "logo/image/font/color/doc")
    private String assetType;

    private String name;

    @NotBlank(message = "素材地址不能为空")
    private String url;

    private String metadata;
}
