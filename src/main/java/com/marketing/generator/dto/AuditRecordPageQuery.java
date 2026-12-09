package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "审核记录分页查询")
public class AuditRecordPageQuery {

    @Schema(description = "页码", example = "1")
    private Long current = 1L;

    @Schema(description = "每页条数", example = "10")
    private Long size = 10L;

    @Schema(description = "审核类型(可选): text/image", example = "text")
    private String auditType;

    @Schema(description = "状态(可选): auto_passed/auto_violation/pending_review/review_passed/review_violated/false_alarm",
            example = "pending_review")
    private String status;

    @Schema(description = "风险等级(可选): pass/suspicious/violation", example = "violation")
    private String riskLevel;

    @Schema(description = "起始日期(yyyy-MM-dd HH:mm:ss)", example = "2025-01-01 00:00:00")
    private String startTime;

    @Schema(description = "结束日期(yyyy-MM-dd HH:mm:ss)", example = "2025-12-31 23:59:59")
    private String endTime;
}
