package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "处理审核申诉")
public class AuditAppealHandleRequest {

    @NotNull(message = "处理结果不能为空")
    @Schema(description = "true=申诉通过(误杀), false=驳回")
    private Boolean approve;

    @Size(max = 1000, message = "处理备注不能超过1000字")
    @Schema(description = "处理备注(可选)")
    private String note;
}
