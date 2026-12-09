package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * A10 内容归因事件（点击 / 转化上报）。
 */
@Data
@TableName("content_attribution_event")
public class ContentAttributionEvent {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long publishRecordId;

    private Long flowId;

    private Long userId;

    private Long workspaceId;

    private String platform;

    /** click / conversion */
    private String eventType;

    private String utmSource;

    private String utmMedium;

    private String utmCampaign;

    private String landingPage;

    private String orderNo;

    private String ip;

    private String userAgent;

    private LocalDateTime occurredAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
