package com.marketing.generator.integration;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.service.ApiKeyService;
import org.springframework.stereotype.Component;

import java.util.Collections;

@Component
public class HotTopicClient extends AbstractApiClient {

    private static final String BASE_URL = "https://60s.viki.moe/v2/";
    private static final int SHORT_TIMEOUT_MS = 10000;
    private static final int QUICK_CONNECT_TIMEOUT_MS = 3000;
    private static final int QUICK_READ_TIMEOUT_MS = 5000;

    public HotTopicClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig) {
        super(apiKeyService, httpClientConfig);
    }

    public String fetchHot(String platform) {
        String url = BASE_URL + platform;
        return doGet(url, Collections.emptyMap(), SHORT_TIMEOUT_MS, SHORT_TIMEOUT_MS);
    }

    /**
     * 页面热点标签使用：单次快速请求，不重试，失败返回 null，避免标签区长时间等待。
     */
    public String fetchHotQuick(String platform) {
        String url = BASE_URL + platform;
        try (HttpResponse response = HttpRequest.get(url)
                .setConnectionTimeout(QUICK_CONNECT_TIMEOUT_MS)
                .setReadTimeout(QUICK_READ_TIMEOUT_MS)
                .execute()) {
            return response.isOk() ? response.body() : null;
        } catch (Exception e) {
            return null;
        }
    }
}
