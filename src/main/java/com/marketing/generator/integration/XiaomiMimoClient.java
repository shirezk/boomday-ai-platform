package com.marketing.generator.integration;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.service.ApiKeyService;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class XiaomiMimoClient extends AbstractApiClient {

    private static final String CHAT_URL = "https://api.xiaomimimo.com/v1/chat/completions";
    private static final String PROVIDER = "xiaomi_mimo";

    public XiaomiMimoClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig) {
        super(apiKeyService, httpClientConfig);
    }

    public String chat(String model, String systemPrompt, String userPrompt) {
        JSONObject body = new JSONObject();
        body.set("model", model);
        body.set("stream", false);
        JSONArray messages = new JSONArray();
        JSONObject system = new JSONObject();
        system.set("role", "system");
        system.set("content", systemPrompt);
        JSONObject user = new JSONObject();
        user.set("role", "user");
        user.set("content", userPrompt);
        messages.add(system);
        messages.add(user);
        body.set("messages", messages);

        Map<String, String> headers = jsonHeaders(getApiKey(PROVIDER));
        String resp = doPost(CHAT_URL, headers, body.toString(),
                httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
        return parseContent(resp);
    }
}
