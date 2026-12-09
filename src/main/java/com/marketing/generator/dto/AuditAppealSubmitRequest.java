package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "提交审核申诉")
public class AuditAppealSubmitRequest {

    @NotNull(message = "审核记录ID不能为空")
    @Schema(description = "被申诉的审核记录ID")
    private Long auditRecordId;

    @Schema(description = "关联发布流ID(可选)")
    private Long publishFlowId;

    @NotBlank(message = "申诉理由不能为空")
    @Size(max = 1000, message = "申诉理由不能超过1000字")
    @Schema(description = "申诉理由")
    private String reason;
}
