package com.marketing.generator.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "aitoearn")
public class AitoEarnProperties {

    /**
     * AiToEarn 开放平台 API 基础地址
     */
    private String baseUrl = "https://aitoearn.cn/api/v2";

    /**
     * MCP 服务地址
     */
    private String mcpUrl = "https://aitoearn.cn/api/unified/mcp";

    /**
     * SSE 推送地址
     */
    private String sseUrl = "https://aitoearn.cn/api/unified/sse";

    /**
     * 默认 API Key（从环境变量 AITOEARN_API_KEY 注入）
     */
    private String defaultApiKey = "";

    /**
     * sys_api_key 表中对应的 provider 标识
     */
    private String provider = "aitoearn";
}
