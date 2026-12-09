package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "品牌联网搜索来源")
public class BrandSearchSource {

    @Schema(description = "标题")
    private String title;

    @Schema(description = "原文链接")
    private String url;

    @Schema(description = "站点/媒体名称")
    private String site;

    @Schema(description = "发布时间")
    private String date;
}
