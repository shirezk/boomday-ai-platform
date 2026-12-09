package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 告警通知配置：邮件收件人、Webhook 地址与静默窗口。
 */
@Data
@Schema(description = "告警通知配置")
public class AlertNotifyConfigDTO {

    @Schema(description = "邮件收件人，多个用英文逗号分隔；留空表示不发送邮件")
    private String emailRecipients;

    @Schema(description = "Webhook 地址；留空表示不推送")
    private String webhookUrl;

    @Schema(description = "静默窗口（分钟）：相同类型+标题的告警在该时间内只记一次，0 表示不去重")
    private Integer silenceMinutes;
}
