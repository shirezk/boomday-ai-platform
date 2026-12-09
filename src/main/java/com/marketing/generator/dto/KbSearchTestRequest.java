package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "知识库检索测试请求")
public class KbSearchTestRequest {

    @NotBlank(message = "问题不能为空")
    @Schema(description = "检索问题", requiredMode = Schema.RequiredMode.REQUIRED)
    private String question;

    @Schema(description = "返回Top-K数量", example = "5")
    private Integer topK = 5;
}
