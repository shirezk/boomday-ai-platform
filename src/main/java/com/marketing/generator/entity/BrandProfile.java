package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("brand_profile")
@Schema(description = "品牌档案")
public class BrandProfile {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String name;

    private String industry;

    private String audience;

    private String tone;

    @Schema(description = "禁用词(JSON数组)")
    private String bannedWords;

    private String logoUrl;

    @Schema(description = "色板(JSON)")
    private String palette;

    @Schema(description = "字体(JSON)")
    private String fonts;

    @Schema(description = "优秀案例")
    private String cases;

    @Schema(description = "产品目录(JSON)")
    private String productCatalog;

    @Schema(description = "视觉规范(JSON)")
    private String visualSpec;

    @Schema(description = "语气规范")
    private String toneGuidelines;

    @Schema(description = "禁用声明(JSON)")
    private String forbiddenClaims;

    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
