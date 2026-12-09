package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 内容效果日指标。一条 publish_record 在每个 metric_date 对应一条记录。
 */
@Data
@TableName("content_metric_daily")
@Schema(description = "内容效果日指标")
public class ContentMetricDaily {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键")
    private Long id;

    @Schema(description = "发布记录ID")
    private Long publishRecordId;

    @Schema(description = "发布流ID")
    private Long flowId;

    @Schema(description = "所属工作空间ID")
    private Long workspaceId;

    @Schema(description = "平台")
    private String platform;

    @Schema(description = "指标日期")
    private LocalDate metricDate;

    @Schema(description = "曝光量")
    private Long impressions;

    @Schema(description = "点赞")
    private Long likes;

    @Schema(description = "评论")
    private Long comments;

    @Schema(description = "分享")
    private Long shares;

    @Schema(description = "点击")
    private Long clicks;

    @Schema(description = "转化")
    private Long conversions;

    @Schema(description = "花费")
    private BigDecimal spend;

    @Schema(description = "收入")
    private BigDecimal revenue;

    @Schema(description = "原始数据JSON")
    private String rawJson;

    @Schema(description = "数据来源: manual/aitoearn_sync")
    private String source;

    @Schema(description = "A10 UTM 来源")
    private String utmSource;

    @Schema(description = "A10 UTM 媒介")
    private String utmMedium;

    @Schema(description = "A10 UTM 活动")
    private String utmCampaign;

    @Schema(description = "A10 落地页")
    private String landingPage;

    @Schema(description = "A10 关联订单号")
    private String orderNo;

    @Schema(description = "采集批次号")
    private String syncBatch;

    @Schema(description = "最近同步时间")
    private LocalDateTime syncedAt;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;
}
