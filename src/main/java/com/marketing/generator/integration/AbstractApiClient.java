package com.marketing.generator.integration;

import cn.hutool.core.net.url.UrlBuilder;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.service.ApiKeyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public abstract class AbstractApiClient {

    private static final Logger log = LoggerFactory.getLogger(AbstractApiClient.class);

    protected final ApiKeyService apiKeyService;
    protected final HttpClientConfig httpClientConfig;

    /**
     * 任务ID → 提交时使用的 Key。视频类任务必须用同一账号查询，
     * 否则多 Key 时会因串号导致鉴权失败或查不到任务。
     */
    private final Map<String, String> taskKeyCache = new ConcurrentHashMap<>();

    protected AbstractApiClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig) {
        this.apiKeyService = apiKeyService;
        this.httpClientConfig = httpClientConfig;
    }

    protected String getApiKey(String provider) {
        return apiKeyService.getEnabledKey(provider);
    }

    protected Map<String, String> jsonHeaders(String apiKey) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        if (apiKey != null && !apiKey.isEmpty()) {
            headers.put("Authorization", "Bearer " + apiKey);
        }
        return headers;
    }

    protected Map<String, String> bearerHeaders(String apiKey) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (apiKey != null && !apiKey.isEmpty()) {
            headers.put("Authorization", "Bearer " + apiKey);
        }
        return headers;
    }

    /** Provider 下全部启用 Key，供任务型接口逐个尝试，避免首个 Key 失效导致整体不可用。 */
    protected List<String> enabledKeys(String provider) {
        return apiKeyService.getEnabledKeys(provider);
    }

    protected boolean isAuthError(String message) {
        return message != null && (message.contains("HTTP 401") || message.contains("身份验证失败"));
    }

    /**
     * Key 级不可用：鉴权失败、余额/额度不足、限流、无权限。
     * 这类错误重试同一个 Key 无意义，应切换到下一个启用 Key。
     */
    protected boolean isKeyLevelError(String message) {
        if (message == null) {
            return false;
        }
        if (isAuthError(message)) {
            return true;
        }
        if (message.contains("HTTP 402") || message.contains("HTTP 403") || message.contains("HTTP 429")) {
            return true;
        }
        String lower = message.toLowerCase(java.util.Locale.ROOT);
        return message.contains("余额不足")
                || message.contains("无可用资源包")
                || message.contains("额度不足")
                || message.contains("配额不足")
                || lower.contains("insufficient balance")
                || lower.contains("insufficient quota")
                || lower.contains("quota exceeded")
                || lower.contains("rate limit")
                || lower.contains("too many requests");
    }

    /** Key 尾部 4 位，用于日志与错误提示核对，不泄露完整密钥。 */
    protected String tailOf(String key) {
        if (key == null || key.length() < 4) {
            return "****";
        }
        return key.substring(key.length() - 4);
    }

    protected void rememberTaskKey(String taskId, String key) {
        if (taskId == null || taskId.isBlank() || key == null) {
            return;
        }
        if (taskKeyCache.size() > 2000) {
            taskKeyCache.clear();
        }
        taskKeyCache.put(taskId, key);
    }

    protected String cachedTaskKey(String taskId) {
        return taskId == null ? null : taskKeyCache.get(taskId);
    }

    protected void forgetTaskKey(String taskId) {
        if (taskId != null) {
            taskKeyCache.remove(taskId);
        }
    }

    protected void logKeyRetry(String action, int index, int total, String key) {
        log.warn("{}Key不可用, 尝试下一个Key ({}/{}), 尾号={}", action, index + 1, total, tailOf(key));
    }

    protected String doPost(String url, Map<String, String> headers, String body, int connectTimeoutMs, int readTimeoutMs) {
        long start = System.currentTimeMillis();
        try {
            String result = execute(true, url, headers, body, connectTimeoutMs, readTimeoutMs);
            recordCall(true, start);
            return result;
        } catch (RuntimeException e) {
            recordCall(false, start);
            throw e;
        }
    }

    protected String doGet(String url, Map<String, String> headers, int connectTimeoutMs, int readTimeoutMs) {
        long start = System.currentTimeMillis();
        try {
            String result = execute(false, url, headers, null, connectTimeoutMs, readTimeoutMs);
            recordCall(true, start);
            return result;
        } catch (RuntimeException e) {
            recordCall(false, start);
            throw e;
        }
    }

    /**
     * 需要读取第三方 4xx 错误体的场景：4xx 直接返回状态码与响应体，5xx 与网络异常才重试。
     * 与 doPost/doGet 的区别是不会把 401/400 当作调用失败抛出，便于上层解析错误码、错误信息并切换 Key。
     */
    protected ApiResponse exchange(boolean post, String url, Map<String, String> headers, String body,
                                   int connectTimeoutMs, int readTimeoutMs) {
        long start = System.currentTimeMillis();
        try {
            ApiResponse response = exchangeInternal(post, url, headers, body, connectTimeoutMs, readTimeoutMs);
            recordCall(response.isOk(), start);
            return response;
        } catch (RuntimeException e) {
            recordCall(false, start);
            throw e;
        }
    }

    /** 记录 API Key 调用结果；单元测试中可能未注入 ApiKeyService。 */
    private void recordCall(boolean success, long start) {
        if (apiKeyService != null) {
            apiKeyService.recordCall(success, System.currentTimeMillis() - start);
        }
    }

    private ApiResponse exchangeInternal(boolean post, String url, Map<String, String> headers, String body,
                                         int connectTimeoutMs, int readTimeoutMs) {
        int maxRetry = Math.max(1, httpClientConfig.getMaxRetry());
        String lastReason = null;
        for (int attempt = 0; attempt < maxRetry; attempt++) {
            try {
                HttpRequest request = post ? HttpRequest.post(url) : HttpRequest.get(url);
                if (headers != null) {
                    headers.forEach((k, v) -> request.header(k, v));
                }
                request.setConnectionTimeout(connectTimeoutMs);
                request.setReadTimeout(readTimeoutMs);
                if (post && body != null) {
                    request.body(body);
                }
                try (HttpResponse response = request.execute()) {
                    int status = response.getStatus();
                    if (status < 500) {
                        return new ApiResponse(status, response.body());
                    }
                    lastReason = "HTTP " + status + ": " + truncate(response.body());
                }
            } catch (Exception e) {
                lastReason = e.getClass().getSimpleName() + ": " + e.getMessage();
            }
        }
        throw new BusinessException(500, "第三方调用失败: " + url + " " + lastReason);
    }

    /** 原始 HTTP 状态 + 响应体，供 exchange 使用。 */
    public record ApiResponse(int status, String body) {
        public boolean isOk() {
            return status >= 200 && status < 300;
        }
    }

    private String execute(boolean post, String url, Map<String, String> headers, String body, int connectTimeoutMs, int readTimeoutMs) {
        int maxRetry = Math.max(1, httpClientConfig.getMaxRetry());
        String lastReason = null;
        for (int attempt = 0; attempt < maxRetry; attempt++) {
            try {
                HttpRequest request = post ? HttpRequest.post(url) : HttpRequest.get(url);
                if (headers != null) {
                    headers.forEach((k, v) -> request.header(k, v));
                }
                request.setConnectionTimeout(connectTimeoutMs);
                request.setReadTimeout(readTimeoutMs);
                if (post && body != null) {
                    request.body(body);
                }
                try (HttpResponse response = request.execute()) {
                    int status = response.getStatus();
                    if (response.isOk()) {
                        return response.body();
                    }
                    // Key 级失败（鉴权/余额/限流）重试无意义，直接抛出便于上层切换 Key 或提示配置问题
                    if (status == 401 || status == 402 || status == 403 || status == 429) {
                        throw new BusinessException(500, keyLevelMessage(status, truncate(response.body())));
                    }
                    lastReason = "HTTP " + status + ": " + truncate(response.body());
                }
            } catch (BusinessException e) {
                // Key 级失败直接抛出，交由上层切换 Key 或提示配置问题
                throw e;
            } catch (Exception e) {
                lastReason = e.getClass().getSimpleName() + ": " + e.getMessage();
            }
        }
        throw new BusinessException(500, "第三方调用失败: " + url + " " + lastReason);
    }

    /** Key 级失败的统一错误文案，保留 HTTP 状态码供上层识别并切换 Key。 */
    private String keyLevelMessage(int status, String body) {
        String prefix = status == 401 ? "第三方鉴权失败" : "第三方Key不可用";
        return prefix + "(HTTP " + status + "): " + body;
    }

    protected String parseContent(String resp) {
        JSONObject obj = JSONUtil.parseObj(resp);
        JSONArray choices = obj.getJSONArray("choices");
        if (choices == null || choices.isEmpty()) {
            throw new BusinessException(500, "第三方返回无 choices: " + truncate(resp));
        }
        JSONObject message = choices.getJSONObject(0).getJSONObject("message");
        if (message == null) {
            throw new BusinessException(500, "第三方返回无 message: " + truncate(resp));
        }
        return message.getStr("content");
    }

    protected String buildUrl(String base, String... kv) {
        UrlBuilder builder = UrlBuilder.of(base);
        for (int i = 0; i + 1 < kv.length; i += 2) {
            builder.addQuery(kv[i], kv[i + 1]);
        }
        return builder.build();
    }

    private String truncate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 500 ? s.substring(0, 500) : s;
    }
}
