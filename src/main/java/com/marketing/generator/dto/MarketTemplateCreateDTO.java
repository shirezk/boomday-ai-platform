package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "应用市场模板创建/更新请求")
public class MarketTemplateCreateDTO {

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "name不能为空")
    private String name;

    @Schema(description = "模板描述")
    private String description;

    @Schema(description = "分类: 营销/客服/数据/审核/语音/办公/代码/翻译/其他", example = "营销")
    private String category = "其他";

    @Schema(description = "图标(emoji或图标名称)", example = "📕")
    private String icon;

    @Schema(description = "预填参数JSON(含module与params)")
    private String templateConfig;

    @Schema(description = "变量schema声明(JSON)，创建/更新时校验必填变量")
    private String variableSchema;

    @Schema(description = "作者", example = "运营官")
    private String author;

    @Schema(description = "状态: draft/pending/published/rejected", example = "published")
    private String status = "published";

    @Schema(description = "是否推荐: 0否 1是", example = "0")
    private Integer isRecommended = 0;

    @Schema(description = "标签(逗号分隔)", example = "小红书,种草")
    private String tags;
}
