package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "品牌档案请求")
public class BrandProfileDTO {

    @NotBlank(message = "品牌名称不能为空")
    private String name;

    private String industry;

    private String audience;

    private String tone;

    private List<String> bannedWords;

    private String logoUrl;

    private List<String> palette;

    private List<String> fonts;

    private String cases;

    @Schema(description = "产品目录(JSON字符串或文本)")
    private String productCatalog;

    @Schema(description = "视觉规范(JSON字符串或文本)")
    private String visualSpec;

    @Schema(description = "语气规范(文本)")
    private String toneGuidelines;

    @Schema(description = "禁用声明(JSON字符串或文本)")
    private String forbiddenClaims;

    private Integer status;
}
