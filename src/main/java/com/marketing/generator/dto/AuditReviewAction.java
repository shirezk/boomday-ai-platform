package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "审核复核操作请求")
public class AuditReviewAction {

    @Schema(description = "复核结果: review_passed/review_violated/false_alarm",
            example = "review_passed")
    @NotBlank(message = "复核结果不能为空")
    private String result;

    @Schema(description = "复核备注", example = "已人工核查,内容合规")
    private String remark;
}
