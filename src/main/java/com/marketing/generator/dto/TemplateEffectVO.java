package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "模板效果聚合")
public class TemplateEffectVO {

    @Schema(description = "模板ID")
    private Long templateId;

    @Schema(description = "模板名称")
    private String templateName;

    @Schema(description = "分类")
    private String category;

    @Schema(description = "使用次数")
    private Integer useCount;

    @Schema(description = "产生效果数据的内容数")
    private Long contentCount;

    @Schema(description = "曝光合计")
    private Long impressions;

    @Schema(description = "点赞合计")
    private Long likes;

    @Schema(description = "评论合计")
    private Long comments;

    @Schema(description = "分享合计")
    private Long shares;

    @Schema(description = "转化合计")
    private Long conversions;

    @Schema(description = "收入合计")
    private BigDecimal revenue;
}
