package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Schema(description = "会员统计")
public class MembershipStatsVO {

    @Schema(description = "各会员等级用户数(level -> count)")
    private Map<Integer, Long> levelCounts;

    @Schema(description = "等级分布列表(用于图表)")
    private List<LevelStatItem> levelStats;

    @Schema(description = "已支付订单总收入(元)")
    private Double totalRevenue;

    @Schema(description = "已支付订单总数")
    private Long paidOrderCount;

    @Schema(description = "充值订单收入(元)")
    private Double rechargeRevenue;

    @Schema(description = "会员订阅收入(元)")
    private Double membershipRevenue;

    @Data
    @Schema(description = "等级统计项")
    public static class LevelStatItem {
        @Schema(description = "等级名称")
        private String name;
        @Schema(description = "用户数")
        private Long count;
    }
}
