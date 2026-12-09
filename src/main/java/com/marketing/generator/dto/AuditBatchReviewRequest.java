package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "审核批量复核请求")
public class AuditBatchReviewRequest {

    @Schema(description = "审核记录ID列表")
    @NotEmpty(message = "ID列表不能为空")
    private List<Long> ids;

    @Schema(description = "复核结果: review_passed/review_violated/false_alarm",
            example = "review_passed")
    @NotBlank(message = "复核结果不能为空")
    private String result;

    @Schema(description = "复核备注(批量统一填写,可选)")
    private String remark;
}
