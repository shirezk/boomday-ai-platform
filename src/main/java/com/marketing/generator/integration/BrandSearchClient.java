package com.marketing.generator.integration;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.service.ApiKeyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 品牌联网搜索客户端：以 DeepSeek Search 为主通道，智谱 Web Search 为备用通道。
 * <p>
 * DeepSeek 直接复用现有 DeepSeek Key（也可单独配置 deepseek_search）；
 * 失败时再尝试智谱。全部失败或未配置时返回空列表，由调用方降级为不联网生成，不阻断文案生成。
 */
@Component
public class BrandSearchClient extends AbstractApiClient {

    private static final Logger log = LoggerFactory.getLogger(BrandSearchClient.class);

    private static final String ZHIPU_SEARCH_URL = "https://open.bigmodel.cn/api/paas/v4/web_search";
    private static final String DEEPSEEK_SEARCH_URL = "https://api.deepseek.com/v1/tools/search";
    private static final int CONNECT_TIMEOUT_MS = 3000;
    private static final int READ_TIMEOUT_MS = 8000;
    private static final int PROVIDER_TIMEOUT_MS = 6000;
    private static final int TOTAL_TIMEOUT_MS = 10000;
    private static final int TOP_N = 5;

    public BrandSearchClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig) {
        super(apiKeyService, httpClientConfig);
    }

    /**
     * 搜索品牌公开信息。查询语句会按 DeepSeek 的 128 字符上限截断。
     */
    public List<SearchHit> search(String query) {
        if (!StringUtils.hasText(query)) {
            return List.of();
        }
        String safeQuery = query.trim();
        if (safeQuery.length() > 120) {
            safeQuery = safeQuery.substring(0, 120);
        }
        List<SearchHit> hits = searchByDeepSeek(safeQuery);
        if (!hits.isEmpty()) {
            return hits;
        }
        return searchByZhipu(safeQuery);
    }

    private List<SearchHit> searchByZhipu(String query) {
        JSONObject body = new JSONObject();
        body.set("search_engine", "search_pro");
        body.set("search_query", query);
        body.set("count", TOP_N);
        body.set("search_recency_filter", "noLimit");
        body.set("content_size", "medium");
        String resp = postWithKeys(List.of("zhipu_search", "zhipu_video", "zhipu_embedding"),
                ZHIPU_SEARCH_URL, body.toString(), "智谱联网搜索");
        return parseZhipu(resp);
    }

    private List<SearchHit> searchByDeepSeek(String query) {
        JSONObject body = new JSONObject();
        body.set("query", query);
        body.set("count", TOP_N);
        body.set("need_content", false);
        String resp = postWithKeys(List.of("deepseek_search", "deepseek"),
                DEEPSEEK_SEARCH_URL, body.toString(), "DeepSeek 联网搜索");
        return parseDeepSeek(resp);
    }

    /**
     * 依次使用各 provider 下的启用 Key 调用接口；任一成功即返回响应体，全部失败返回 null。
     * 搜索属于「锦上添花」能力，不做重试，并用总超时预算保证不长时间阻塞文案生成。
     */
    private String postWithKeys(List<String> providers, String url, String body, String action) {
        long totalDeadline = System.currentTimeMillis() + TOTAL_TIMEOUT_MS;
        for (String provider : providers) {
            List<String> keys;
            try {
                keys = enabledKeys(provider);
            } catch (Exception e) {
                // 未配置该 provider，继续尝试下一个
                continue;
            }
            long providerDeadline = Math.min(totalDeadline, System.currentTimeMillis() + PROVIDER_TIMEOUT_MS);
            for (String key : keys) {
                long remain = providerDeadline - System.currentTimeMillis();
                if (remain <= 500) {
                    break;
                }
                int readTimeout = (int) Math.min(READ_TIMEOUT_MS, remain);
                int connectTimeout = Math.min(CONNECT_TIMEOUT_MS, readTimeout);
                try (HttpResponse response = HttpRequest.post(url)
                        .headerMap(jsonHeaders(key), true)
                        .setConnectionTimeout(connectTimeout)
                        .setReadTimeout(readTimeout)
                        .body(body)
                        .execute()) {
                    if (response.isOk() && StringUtils.hasText(response.body())) {
                        return response.body();
                    }
                    log.warn("{}调用失败 provider={} 尾号={} HTTP {}", action, provider,
                            tailOf(key), response.getStatus());
                } catch (Exception e) {
                    log.warn("{}调用失败 provider={} 尾号={}: {}", action, provider,
                            tailOf(key), e.getMessage());
                }
            }
        }
        return null;
    }

    private List<SearchHit> parseZhipu(String resp) {
        if (!StringUtils.hasText(resp)) {
            return List.of();
        }
        List<SearchHit> hits = new ArrayList<>();
        Set<String> seenUrls = new LinkedHashSet<>();
        try {
            JSONObject obj = JSONUtil.parseObj(resp);
            JSONArray arr = obj.getJSONArray("search_result");
            if (arr == null) {
                return List.of();
            }
            for (int i = 0; i < arr.size(); i++) {
                JSONObject item = arr.getJSONObject(i);
                if (item == null) {
                    continue;
                }
                String url = item.getStr("link");
                if (!StringUtils.hasText(url) || !seenUrls.add(url)) {
                    continue;
                }
                hits.add(new SearchHit(item.getStr("title"), url, item.getStr("media"),
                        item.getStr("publish_date"), item.getStr("content")));
            }
        } catch (Exception e) {
            log.warn("解析智谱搜索结果失败: {}", e.getMessage());
            return List.of();
        }
        return hits;
    }

    private List<SearchHit> parseDeepSeek(String resp) {
        if (!StringUtils.hasText(resp)) {
            return List.of();
        }
        List<SearchHit> hits = new ArrayList<>();
        Set<String> seenUrls = new LinkedHashSet<>();
        try {
            JSONObject obj = JSONUtil.parseObj(resp);
            JSONArray arr = obj.getJSONArray("results");
            if (arr == null) {
                return List.of();
            }
            for (int i = 0; i < arr.size(); i++) {
                JSONObject item = arr.getJSONObject(i);
                if (item == null) {
                    continue;
                }
                String url = item.getStr("url");
                if (!StringUtils.hasText(url) || !seenUrls.add(url)) {
                    continue;
                }
                String snippet = item.getStr("snippet");
                if (!StringUtils.hasText(snippet)) {
                    snippet = item.getStr("summary");
                }
                if (!StringUtils.hasText(snippet)) {
                    snippet = item.getStr("content");
                }
                hits.add(new SearchHit(item.getStr("title"), url, item.getStr("site_name"),
                        item.getStr("date"), snippet));
            }
        } catch (Exception e) {
            log.warn("解析 DeepSeek 搜索结果失败: {}", e.getMessage());
            return List.of();
        }
        return hits;
    }

    /**
     * 搜索结果条目（含用于拼接上下文的摘要文本）。
     */
    public record SearchHit(String title, String url, String site, String date, String snippet) {
    }
}
