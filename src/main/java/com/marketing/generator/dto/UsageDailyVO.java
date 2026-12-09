package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Schema(description = "按日用量")
public class UsageDailyVO {

    @Schema(description = "工作空间ID（B13 管理端查询时返回）")
    private Long workspaceId;

    @Schema(description = "日期")
    private LocalDate usageDate;

    @Schema(description = "功能/模块标识")
    private String feature;

    @Schema(description = "调用次数")
    private Integer calls;

    @Schema(description = "消耗积分")
    private Integer points;

    @Schema(description = "折算成本(元)")
    private BigDecimal cost;
}
