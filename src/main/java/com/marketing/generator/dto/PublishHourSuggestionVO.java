package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "A11 最佳发布时间建议项")
public class PublishHourSuggestionVO {

    @Schema(description = "发布小时(0-23)")
    private Integer hour;

    @Schema(description = "累计曝光")
    private Long impressions;

    @Schema(description = "累计点击")
    private Long clicks;

    @Schema(description = "累计转化")
    private Long conversions;

    @Schema(description = "加权得分 = 曝光*0.1 + 点击*2 + 转化*5")
    private Double score;
}
