package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 审核申诉视图：在申诉单基础上带出原审核记录内容与处理时限，便于判断误报与排优先级。
 */
@Data
@Schema(description = "审核申诉视图")
public class AuditAppealVO {

    @Schema(description = "申诉ID")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "审核记录ID")
    private Long auditRecordId;

    @Schema(description = "发布流程ID")
    private Long publishFlowId;

    @Schema(description = "申诉理由")
    private String reason;

    @Schema(description = "状态: pending/approved/rejected")
    private String status;

    @Schema(description = "处理人ID")
    private Long handlerId;

    @Schema(description = "处理备注")
    private String handleNote;

    @Schema(description = "提交时间")
    private LocalDateTime createdAt;

    @Schema(description = "处理时间")
    private LocalDateTime handledAt;

    @Schema(description = "原审核类型: text/image")
    private String auditType;

    @Schema(description = "原审核文本内容")
    private String inputContent;

    @Schema(description = "原审核图片地址")
    private String inputImageUrl;

    @Schema(description = "原审核风险等级")
    private String riskLevel;

    @Schema(description = "原审核综合分")
    private BigDecimal overallScore;

    @Schema(description = "原审核状态")
    private String auditStatus;

    @Schema(description = "原审核时间")
    private LocalDateTime auditTime;

    @Schema(description = "处理截止时间(提交后48小时)")
    private LocalDateTime deadline;

    @Schema(description = "是否已超时未处理")
    private Boolean overdue;
}
