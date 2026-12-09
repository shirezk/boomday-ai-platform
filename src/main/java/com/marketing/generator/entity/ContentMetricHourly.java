package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A11 内容效果小时指标：用于最佳发布时间建议。
 */
@Data
@TableName("content_metric_hourly")
public class ContentMetricHourly {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long publishRecordId;

    private Long flowId;

    private Long workspaceId;

    private LocalDate metricDate;

    private Integer metricHour;

    private Long impressions;

    private Long likes;

    private Long comments;

    private Long shares;

    private Long clicks;

    private Long conversions;

    private BigDecimal spend;

    private BigDecimal revenue;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
