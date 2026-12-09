package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "MCP集成配置保存请求")
public class McpConfigDTO {

    @Schema(description = "MCP服务地址", example = "https://aitoearn.cn/api/unified/mcp", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "mcpUrl不能为空")
    private String mcpUrl;

    @Schema(description = "SSE服务地址", example = "https://aitoearn.cn/api/unified/sse")
    private String sseUrl;

    @Schema(description = "API Key(明文)，留空表示不修改已保存的密钥", example = "sk-xxxxxxxx")
    private String apiKey;
}
