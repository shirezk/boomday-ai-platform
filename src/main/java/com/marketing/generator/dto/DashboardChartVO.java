package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Schema(description = "仪表盘图表数据")
public class DashboardChartVO {

    @Schema(description = "平台分布饼图数据")
    private List<PieItem> platformDistribution;

    @Schema(description = "近7天模型调用趋势(折线图)")
    private TrendData modelCallTrend;

    @Schema(description = "近7天每日任务量(柱状图)")
    private TrendData taskCountTrend;

    @Data
    @Schema(description = "饼图数据项")
    public static class PieItem {
        @Schema(description = "名称")
        private String name;
        @Schema(description = "数量")
        private Long value;

        public PieItem() {}

        public PieItem(String name, Long value) {
            this.name = name;
            this.value = value;
        }
    }

    @Data
    @Schema(description = "趋势数据(折线图/柱状图通用)")
    public static class TrendData {
        @Schema(description = "日期列表")
        private List<String> dates;
        @Schema(description = "系列数据(模型名->每日数量)")
        private Map<String, List<Long>> series;
    }
}
