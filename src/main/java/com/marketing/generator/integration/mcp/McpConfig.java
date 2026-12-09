package com.marketing.generator.integration.mcp;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("aitoearn_config")
@Schema(description = "AiToEarn MCP集成配置")
public class McpConfig {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "MCP服务地址", example = "https://aitoearn.cn/api/unified/mcp")
    private String mcpUrl;

    @Schema(description = "SSE服务地址", example = "https://aitoearn.cn/api/unified/sse")
    private String sseUrl;

    @Schema(description = "API Key(AES密文)")
    private String apiKey;

    @Schema(description = "已启用工具列表(JSON)")
    private String enabledTools;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
