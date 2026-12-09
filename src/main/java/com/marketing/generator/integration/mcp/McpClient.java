package com.marketing.generator.integration.mcp;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.service.ApiKeyService;
import com.marketing.generator.integration.AbstractApiClient;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AiToEarn MCP 协议 HTTP 客户端。
 * <p>
 * 通过 MCP 协议(JSON-RPC 2.0 over HTTP)调用 AiToEarn MCP 服务,
 * 提供工具列表、工具调用、连通性测试能力。
 */
@Component
public class McpClient extends AbstractApiClient {

    private static final String JSONRPC_VERSION = "2.0";

    public McpClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig) {
        super(apiKeyService, httpClientConfig);
    }

    /**
     * 构造 MCP 请求头: x-api-key + Content-Type + Accept
     * <p>
     * MCP 协议规范要求客户端必须同时声明接受 application/json 与 text/event-stream,
     * 否则服务端返回 HTTP 406 Not Acceptable。
     */
    private Map<String, String> mcpHeaders(String apiKey) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("Accept", "application/json, text/event-stream");
        if (apiKey != null && !apiKey.isEmpty()) {
            headers.put("x-api-key", apiKey);
        }
        return headers;
    }

    /**
     * 执行一次 JSON-RPC 调用并返回结果对象。
     */
    private JSONObject rpc(String mcpUrl, String apiKey, String method, Object params) {
        JSONObject body = new JSONObject();
        body.set("jsonrpc", JSONRPC_VERSION);
        body.set("id", System.currentTimeMillis());
        body.set("method", method);
        if (params != null) {
            body.set("params", params);
        }
        Map<String, String> headers = mcpHeaders(apiKey);
        String resp = doPost(mcpUrl, headers, body.toString(),
                httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
        JSONObject obj;
        try {
            obj = JSONUtil.parseObj(resp);
        } catch (Exception e) {
            throw new BusinessException(500, "MCP 响应解析失败: " + truncate(resp));
        }
        if (obj.get("error") != null) {
            JSONObject err = obj.getJSONObject("error");
            String msg = err == null ? "未知错误" : err.getStr("message");
            throw new BusinessException(500, "MCP 调用失败: " + msg);
        }
        return obj;
    }

    /**
     * 列出 MCP 服务提供的所有工具能力。
     */
    public List<McpTool> listTools(String mcpUrl, String apiKey) {
        JSONObject result = rpc(mcpUrl, apiKey, "tools/list", null);
        List<McpTool> tools = new ArrayList<>();
        JSONObject resObj = result.getJSONObject("result");
        if (resObj == null) {
            return tools;
        }
        JSONArray arr = resObj.getJSONArray("tools");
        if (arr == null) {
            return tools;
        }
        for (int i = 0; i < arr.size(); i++) {
            JSONObject t = arr.getJSONObject(i);
            McpTool tool = new McpTool();
            tool.setName(t.getStr("name"));
            tool.setDescription(t.getStr("description"));
            tool.setEnabled(1);
            tools.add(tool);
        }
        return tools;
    }

    /**
     * 调用指定 MCP 工具并返回原始结果(JSON 字符串)。
     */
    public String callTool(String mcpUrl, String apiKey, String toolName, Map<String, Object> args) {
        JSONObject params = new JSONObject();
        params.set("name", toolName);
        JSONObject argsObj = new JSONObject();
        if (args != null) {
            args.forEach(argsObj::set);
        }
        params.set("arguments", argsObj);
        JSONObject result = rpc(mcpUrl, apiKey, "tools/call", params);
        JSONObject resObj = result.getJSONObject("result");
        if (resObj == null) {
            return result.toString();
        }
        return resObj.toString();
    }

    /**
     * 测试与 AiToEarn MCP 服务的连通性, 同时返回可用工具列表。
     */
    public TestResult testConnection(String mcpUrl, String apiKey) {
        List<McpTool> tools = listTools(mcpUrl, apiKey);
        TestResult tr = new TestResult();
        tr.ok = true;
        tr.tools = tools;
        tr.message = "连接成功,可用工具 " + tools.size() + " 个";
        return tr;
    }

    private String truncate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 500 ? s.substring(0, 500) : s;
    }

    /**
     * 测试结果包装: 连通性 + 工具列表。
     */
    public static class TestResult {
        private boolean ok;
        private String message;
        private List<McpTool> tools;

        public boolean isOk() { return ok; }
        public void setOk(boolean ok) { this.ok = ok; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
        public List<McpTool> getTools() { return tools; }
        public void setTools(List<McpTool> tools) { this.tools = tools; }
    }
}
