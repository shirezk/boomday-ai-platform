package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "A10 归因事件上报")
public class AttributionEventRequest {

    @Schema(description = "发布记录ID(可选)")
    private Long publishRecordId;

    @Schema(description = "发布流ID(可选)")
    private Long flowId;

    @Schema(description = "平台(可选)")
    private String platform;

    @Schema(description = "事件类型: click/conversion，默认 click", example = "click")
    private String eventType;

    @Size(max = 64)
    @Schema(description = "UTM 来源")
    private String utmSource;

    @Size(max = 64)
    @Schema(description = "UTM 媒介")
    private String utmMedium;

    @Size(max = 128)
    @Schema(description = "UTM 活动")
    private String utmCampaign;

    @Size(max = 500)
    @Schema(description = "落地页")
    private String landingPage;

    @Size(max = 64)
    @Schema(description = "订单号(转化事件)")
    private String orderNo;
}
