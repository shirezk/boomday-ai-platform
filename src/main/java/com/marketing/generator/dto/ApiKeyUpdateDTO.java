package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "API密钥更新请求")
public class ApiKeyUpdateDTO {

    @Schema(description = "API密钥(明文,为空则不修改,非空则重新加密入库)", example = "sk-newxxxxxxx")
    private String apiKey;

    @Schema(description = "用途说明", example = "DeepSeek LLM")
    private String purpose;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled;

    @Schema(description = "是否默认Key: 1是 0否", example = "0")
    private Integer isDefault;

    @Schema(description = "轮询权重(1-100)", example = "1")
    private Integer weight;

    @Schema(description = "月度调用额度, 传 0 表示清除限制", example = "10000")
    private Integer monthlyQuota;

    @Schema(description = "备注", example = "轮换后的密钥")
    private String remark;
}
