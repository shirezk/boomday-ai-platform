package com.marketing.generator.integration.aitoearn;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.AitoEarnProperties;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.integration.AbstractApiClient;
import com.marketing.generator.service.ApiKeyService;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AiToEarn 统一 HTTP 客户端
 * <p>
 * 鉴权头：X-Api-Key（与 OpenAI 风格 Bearer 不同）
 * 所有 AiToEarn 模块的 HTTP 调用都通过此客户端进行。
 */
@Component
public class AitoEarnClient extends AbstractApiClient {

    private static final String HEADER_API_KEY = "X-Api-Key";

    private final AitoEarnProperties properties;

    public AitoEarnClient(ApiKeyService apiKeyService,
                          HttpClientConfig httpClientConfig,
                          AitoEarnProperties properties) {
        super(apiKeyService, httpClientConfig);
        this.properties = properties;
    }

    /**
     * 获取指定用户的 API Key
     * <p>
     * 优先级：
     * 1. aitoearn_config 表中该用户的 apiKey（Task 1 创建，本任务用 try-catch 降级）
     * 2. sys_api_key 表中 provider=aitoearn 的启用 key
     * 3. application.yml 中的 defaultApiKey
     */
    public String getApiKeyForUser(Long userId) {
        if (userId != null) {
            String userKey = lookupUserApiKey(userId);
            if (userKey != null && !userKey.isEmpty()) {
                return userKey;
            }
        }
        String sysKey = null;
        try {
            sysKey = getApiKey(properties.getProvider());
        } catch (Exception ignored) {
            // sys_api_key 表可能无 aitoearn provider 记录，降级
        }
        if (sysKey != null && !sysKey.isEmpty()) {
            return sysKey;
        }
        return properties.getDefaultApiKey();
    }

    /**
     * 从 aitoearn_config 表读取用户的 apiKey（Task 1 创建该表，本任务先假设无表则降级）
     */
    private String lookupUserApiKey(Long userId) {
        // aitoearn_config 表由 Task 1 创建，本任务不直接依赖该表
        // 后续 Task 1 完成后，可通过注入 AitoEarnConfigMapper 替换此实现
        return null;
    }

    /**
     * 构建带 X-Api-Key 鉴权头的 GET 请求
     */
    public String get(String path, Map<String, String> params, Long userId) {
        String url = buildUrl(properties.getBaseUrl() + path, toKvArray(params));
        Map<String, String> headers = apiKeyHeaders(getApiKeyForUser(userId));
        return doGet(url, headers,
                httpClientConfig.getConnectTimeout(),
                httpClientConfig.getReadTimeout());
    }

    /**
     * 构建带 X-Api-Key 鉴权头的 POST 请求
     */
    public String post(String path, Object body, Long userId) {
        String url = properties.getBaseUrl() + path;
        Map<String, String> headers = apiKeyHeaders(getApiKeyForUser(userId));
        String json = body == null ? "{}" : JSONUtil.toJsonStr(body);
        return doPost(url, headers, json,
                httpClientConfig.getConnectTimeout(),
                httpClientConfig.getReadTimeout());
    }

    /**
     * 仅含 X-Api-Key 头（无 Authorization Bearer）
     */
    private Map<String, String> apiKeyHeaders(String apiKey) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("Accept", "application/json");
        if (apiKey != null && !apiKey.isEmpty()) {
            headers.put(HEADER_API_KEY, apiKey);
        }
        return headers;
    }

    private String[] toKvArray(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return new String[0];
        }
        String[] kv = new String[params.size() * 2];
        int i = 0;
        for (Map.Entry<String, String> e : params.entrySet()) {
            kv[i++] = e.getKey();
            kv[i++] = e.getValue() == null ? "" : e.getValue();
        }
        return kv;
    }

    /**
     * 解析 AiToEarn 标准响应：{ code, message, data }
     * 失败抛 BusinessException
     */
    public String parseData(String resp) {
        if (resp == null || resp.isEmpty()) {
            throw new BusinessException(500, "AiToEarn 返回空响应");
        }
        var obj = JSONUtil.parseObj(resp);
        Integer code = obj.getInt("code");
        if (code != null && code != 0 && code != 200) {
            String msg = obj.getStr("message", "AiToEarn 调用失败");
            throw new BusinessException(500, "AiToEarn 错误[" + code + "]: " + msg);
        }
        var data = obj.get("data");
        if (data == null) {
            return obj.toString();
        }
        return data.toString();
    }
}
