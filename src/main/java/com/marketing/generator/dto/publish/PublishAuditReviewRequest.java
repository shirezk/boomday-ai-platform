package com.marketing.generator.dto.publish;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 管理端发布内容复核请求。
 */
@Data
@Schema(description = "发布内容复核请求")
public class PublishAuditReviewRequest {

    @Schema(description = "复核结果: passed/rejected", example = "passed")
    @NotBlank(message = "复核结果不能为空")
    private String result;

    @Schema(description = "复核备注")
    private String remark;
}
