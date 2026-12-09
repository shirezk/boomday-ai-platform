package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 结果反馈请求体。
 */
@Data
@Schema(description = "结果反馈")
public class TaskFeedbackRequest {

    @Schema(description = "useful/useless/error", requiredMode = Schema.RequiredMode.REQUIRED)
    private String rating;

    @Schema(description = "错误类型: fact/compliance/format/duplicate/other")
    private String reason;

    @Schema(description = "补充说明，最多1000字")
    private String detail;
}
