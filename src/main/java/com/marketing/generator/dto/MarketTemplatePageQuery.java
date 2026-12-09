package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "应用市场模板分页查询")
public class MarketTemplatePageQuery {

    @Schema(description = "页码", example = "1")
    private Long page = 1L;

    @Schema(description = "每页条数", example = "12")
    private Long size = 12L;

    @Schema(description = "分类(可选)", example = "营销")
    private String category;

    @Schema(description = "关键词搜索(可选)", example = "小红书")
    private String keyword;

    @Schema(description = "排序方式: popular/rating/latest", example = "popular")
    private String sort = "popular";
}
