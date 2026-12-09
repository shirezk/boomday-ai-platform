package com.marketing.generator.integration.mcp;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "MCP工具能力")
public class McpTool {

    @Schema(description = "能力名称", example = "list_platforms")
    private String name;

    @Schema(description = "能力描述", example = "获取 AiToEarn 支持的平台列表")
    private String description;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled;
}
