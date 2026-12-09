package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "仪表盘统计数据")
public class DashboardStatsVO {

    @Schema(description = "用户总数", example = "128")
    private Long userCount;

    @Schema(description = "今日任务数", example = "36")
    private Long todayTaskCount;

    @Schema(description = "积分总额(所有用户余额之和)", example = "5600")
    private Long totalPoints;

    @Schema(description = "模型调用次数(积分流水消耗记录数)", example = "842")
    private Long modelCallCount;

    @Schema(description = "用户数环比增长百分比(近7天新增 vs 前7天)")
    private Double userGrowth;

    @Schema(description = "任务数环比增长百分比(今日 vs 昨日)")
    private Double taskGrowth;

    @Schema(description = "积分发放环比增长百分比(近7天充值 vs 前7天)")
    private Double pointsGrowth;

    @Schema(description = "调用次数环比增长百分比(近7天 vs 前7天)")
    private Double callGrowth;
}
