package com.marketing.generator.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 内容效果聚合中间行：日指标 + 发布流上的模板/品牌归属。
 */
@Data
public class ContentMetricRow {

    private Long id;

    private Long publishRecordId;

    private Long flowId;

    private String platform;

    private LocalDate metricDate;

    private Long impressions;

    private Long likes;

    private Long comments;

    private Long shares;

    private Long clicks;

    private Long conversions;

    private BigDecimal spend;

    private BigDecimal revenue;

    private Long templateId;

    private Long brandId;

    /** 发布流标题，用于内容级明细 */
    private String flowTitle;

    /** 发布流计划发布时间，用于内容级明细 */
    private LocalDateTime scheduledAt;

    /** 发布记录上的原帖地址 */
    private String postUrl;
}
