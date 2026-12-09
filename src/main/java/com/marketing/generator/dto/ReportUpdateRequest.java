package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "报表更新请求")
public class ReportUpdateRequest {

    @Schema(description = "报表名称")
    private String name;

    @Schema(description = "报表描述")
    private String description;

    @Schema(description = "图表类型: table/bar/line/pie")
    private String chartType;

    @Schema(description = "AI洞察文本")
    private String aiInsight;

    @Schema(description = "刷新间隔(分钟)")
    private Integer refreshIntervalMinutes;
}
