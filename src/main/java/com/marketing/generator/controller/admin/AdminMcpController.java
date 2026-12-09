package com.marketing.generator.controller.admin;

import com.marketing.generator.common.Result;
import com.marketing.generator.dto.McpConfigDTO;
import com.marketing.generator.integration.mcp.McpClient;
import com.marketing.generator.integration.mcp.McpConfig;
import com.marketing.generator.integration.mcp.McpConfigService;
import com.marketing.generator.integration.mcp.McpTool;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Tag(name = "MCP集成配置")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/mcp")
public class AdminMcpController {

    private final McpConfigService mcpConfigService;

    public AdminMcpController(McpConfigService mcpConfigService) {
        this.mcpConfigService = mcpConfigService;
    }

    @Operation(summary = "保存MCP配置", description = "保存或更新当前用户的 AiToEarn MCP 集成配置,API Key 经 AES 加密入库")
    @PostMapping("/save")
    public Result<Long> save(@RequestBody @Valid McpConfigDTO dto) {
        return Result.success(mcpConfigService.save(dto));
    }

    @Operation(summary = "测试MCP连接", description = "测试当前用户已保存配置的连通性,同时返回可用工具列表")
    @PostMapping("/test")
    public Result<McpClient.TestResult> test() {
        return Result.success(mcpConfigService.test());
    }

    @Operation(summary = "列出MCP工具", description = "列出当前用户配置下 MCP 服务提供的所有工具能力")
    @GetMapping("/tools")
    public Result<List<McpTool>> tools() {
        return Result.success(mcpConfigService.listTools());
    }

    @Operation(summary = "调用MCP工具", description = "调用当前用户配置下的指定 MCP 工具")
    @PostMapping("/call")
    public Result<String> call(@RequestBody Map<String, Object> body) {
        String toolName = body == null ? null : (String) body.get("toolName");
        @SuppressWarnings("unchecked")
        Map<String, Object> args = (Map<String, Object>) body.get("args");
        return Result.success(mcpConfigService.callTool(toolName, args));
    }

    @Operation(summary = "获取平台 MCP 配置", description = "返回平台级 MCP 配置(API Key 脱敏)")
    @GetMapping("/config")
    public Result<McpConfig> config() {
        return Result.success(mcpConfigService.getPlatformConfig());
    }

    @Operation(summary = "保存工具启停", description = "将工具启用状态保存为平台级配置")
    @PostMapping("/tools/enabled")
    public Result<Void> saveEnabledTools(@RequestBody List<McpTool> tools) {
        mcpConfigService.saveEnabledTools(tools);
        return Result.success();
    }
}
