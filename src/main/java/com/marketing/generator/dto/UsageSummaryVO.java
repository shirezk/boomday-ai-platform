package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "用量汇总")
public class UsageSummaryVO {

    @Schema(description = "调用次数合计")
    private Long calls;

    @Schema(description = "消耗积分合计")
    private Long points;

    @Schema(description = "折算成本合计(元)")
    private BigDecimal cost;

    @Schema(description = "当前套餐")
    private String planCode;

    @Schema(description = "月度预算(元)，为空表示未设置")
    private BigDecimal monthlyBudget;

    @Schema(description = "本月已用成本(元)")
    private BigDecimal monthCost;

    @Schema(description = "预算使用比例，未设置预算时为空")
    private BigDecimal budgetUsageRatio;
}
