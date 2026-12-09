package com.marketing.generator.integration;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.service.ApiKeyService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class ZhipuEmbeddingClient extends AbstractApiClient {

    private static final String EMBED_URL = "https://open.bigmodel.cn/api/paas/v4/embeddings";
    private static final String PROVIDER = "zhipu_embedding";
    private static final String MODEL = "embedding-3";

    public ZhipuEmbeddingClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig) {
        super(apiKeyService, httpClientConfig);
    }

    public List<Float> embed(String text) {
        JSONObject body = new JSONObject();
        body.set("model", MODEL);
        body.set("input", text);

        Map<String, String> headers = jsonHeaders(getApiKey(PROVIDER));
        String resp = doPost(EMBED_URL, headers, body.toString(),
                httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());

        JSONArray data = JSONUtil.parseObj(resp).getJSONArray("data");
        if (data == null || data.isEmpty()) {
            throw new BusinessException(500, "智谱 embedding 返回无 data: " + resp);
        }
        JSONArray embedding = data.getJSONObject(0).getJSONArray("embedding");
        List<Float> result = new ArrayList<>(embedding.size());
        for (Object o : embedding) {
            result.add(((Number) o).floatValue());
        }
        return result;
    }
}
