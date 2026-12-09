package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 内容效果看板。
 */
@Data
@Schema(description = "内容效果看板")
public class ContentMetricDashboardVO {

    @Schema(description = "统计起始日期")
    private LocalDate startDate;

    @Schema(description = "统计结束日期")
    private LocalDate endDate;

    @Schema(description = "已发布内容数（发布记录口径）")
    private int publishedCount;

    @Schema(description = "已回收内容数（有指标回流的内容口径）")
    private int recycledCount;

    @Schema(description = "最近一次指标同步时间")
    private LocalDateTime lastSyncedAt;

    @Schema(description = "总计")
    private Totals totals = new Totals();

    @Schema(description = "按日期聚合")
    private List<GroupItem> byDate = new ArrayList<>();

    @Schema(description = "按平台聚合")
    private List<GroupItem> byPlatform = new ArrayList<>();

    @Schema(description = "按模板聚合")
    private List<GroupItem> byTemplate = new ArrayList<>();

    @Schema(description = "按品牌聚合")
    private List<GroupItem> byBrand = new ArrayList<>();

    @Schema(description = "内容级明细（含标题、平台、发布时间与原帖链接）")
    private List<ContentItem> byContent = new ArrayList<>();

    @Data
    @Schema(description = "指标合计")
    public static class Totals {
        private int publishCount;
        private long impressions;
        private long likes;
        private long comments;
        private long shares;
        private long clicks;
        private long conversions;
        private long engagement;
        private BigDecimal spend = BigDecimal.ZERO;
        private BigDecimal revenue = BigDecimal.ZERO;
        private BigDecimal roi;
    }

    @Data
    @Schema(description = "分组指标")
    public static class GroupItem {
        @Schema(description = "分组键: 日期/平台/模板ID/品牌ID")
        private String key;
        @Schema(description = "分组展示名")
        private String label;
        private int publishCount;
        private long impressions;
        private long likes;
        private long comments;
        private long shares;
        private long clicks;
        private long conversions;
        private long engagement;
        private BigDecimal spend = BigDecimal.ZERO;
        private BigDecimal revenue = BigDecimal.ZERO;
        private BigDecimal roi;
    }

    @Data
    @Schema(description = "内容级指标明细")
    public static class ContentItem {
        @Schema(description = "发布记录ID")
        private Long publishRecordId;
        @Schema(description = "发布流ID")
        private Long flowId;
        @Schema(description = "内容标题")
        private String title;
        @Schema(description = "平台代码")
        private String platform;
        @Schema(description = "发布时间")
        private LocalDateTime publishedAt;
        private long impressions;
        private long likes;
        private long comments;
        private long shares;
        private long clicks;
        private long conversions;
        private long engagement;
        private BigDecimal spend = BigDecimal.ZERO;
        private BigDecimal revenue = BigDecimal.ZERO;
        private BigDecimal roi;
        @Schema(description = "原帖链接")
        private String postUrl;
    }
}
