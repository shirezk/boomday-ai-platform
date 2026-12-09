package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "通知偏好")
public class NotificationPreferenceVO {

    @Schema(description = "事件类型: task/generate/audit/refund/publish/subscription/budget/workspace/security/system")
    private String eventType;

    @Schema(description = "站内信开关 1开 0关")
    private Integer inAppEnabled;

    @Schema(description = "邮件开关 1开 0关")
    private Integer emailEnabled;
}
