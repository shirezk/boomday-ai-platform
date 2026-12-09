package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "API密钥创建请求")
public class ApiKeyCreateDTO {

    @Schema(description = "供应商标识，取值: deepseek/minimax_llm/zhipu_embedding/minimax_video/minimax_image/zhipu_video", example = "deepseek", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "provider不能为空")
    private String provider;

    @Schema(description = "API密钥(明文)", example = "sk-xxxxxxxx", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "apiKey不能为空")
    private String apiKey;

    @Schema(description = "用途说明", example = "DeepSeek LLM")
    private String purpose;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled = 1;

    @Schema(description = "是否默认Key: 1是 0否", example = "0")
    private Integer isDefault = 0;

    @Schema(description = "轮询权重(1-100)", example = "1")
    private Integer weight = 1;

    @Schema(description = "月度调用额度, 为空不限制", example = "10000")
    private Integer monthlyQuota;

    @Schema(description = "备注")
    private String remark;
}
