package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "用户工作台概览")
public class UserOverviewVO {

    @Schema(description = "积分余额")
    private Integer points;

    @Schema(description = "本月消耗积分")
    private Integer monthConsumed;

    @Schema(description = "任务总数")
    private Long taskTotal;

    @Schema(description = "任务成功率(百分比)")
    private Integer successRate;

    @Schema(description = "会员等级: 1=免费 2=Pro 3=Pro+ 4=Ultra")
    private Integer membershipLevel;

    @Schema(description = "当前等级可用功能数")
    private Integer featureCount;

    @Schema(description = "当前等级可用模型数")
    private Integer modelCount;

    @Schema(description = "积分消耗折扣(1.0=原价)")
    private BigDecimal discount;

    @Schema(description = "月度积分额度")
    private Integer monthlyCredits;
}
