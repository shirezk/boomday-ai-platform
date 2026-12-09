package com.marketing.generator.integration;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.HttpClientConfig;
import com.marketing.generator.integration.llm.LlmMessage;
import com.marketing.generator.integration.llm.LlmResult;
import com.marketing.generator.service.ApiKeyService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Slf4j
@Component
public class DeepSeekClient extends AbstractApiClient {

    private static final String CHAT_URL = "https://api.deepseek.com/chat/completions";
    private static final String PROVIDER = "deepseek";
    public static final String MODEL_FLASH = "deepseek-v4-flash";
    public static final String MODEL_PRO = "deepseek-v4-pro";

    /** 无模型选择器的功能统一使用的默认文本模型 */
    @Value("${app.llm.default-model:deepseek-v4-flash}")
    private String defaultTextModel;

    /** 默认模型调用失败后的备用模型 */
    @Value("${app.llm.fallback-model:deepseek-chat}")
    private String fallbackTextModel;

    public DeepSeekClient(ApiKeyService apiKeyService, HttpClientConfig httpClientConfig) {
        super(apiKeyService, httpClientConfig);
    }

    /**
     * 默认关闭思考模式：思考会显著拉长响应时间，导致同步接口被网关读超时断开（504）。
     * 确需推理能力的场景请使用带 thinking 参数的重载显式开启。
     */
    public String chat(String model, String systemPrompt, String userPrompt) {
        return chat(model, systemPrompt, userPrompt, false);
    }

    public String chat(String model, String systemPrompt, String userPrompt, boolean thinking) {
        return chat(model, systemPrompt, userPrompt, thinking, 0);
    }

    /**
     * 带输出上限的同步调用，用于健康检查等只需极短响应的场景，避免探活消耗 token。
     */
    public String chat(String model, String systemPrompt, String userPrompt,
                       boolean thinking, int maxTokens) {
        Map<String, String> headers = jsonHeaders(getApiKey(PROVIDER));
        JSONObject body = buildChatBody(model, systemPrompt, userPrompt, thinking);
        if (maxTokens > 0) {
            body.set("max_tokens", maxTokens);
        }
        String resp = doPost(CHAT_URL, headers, body.toString(),
                httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
        return parseContent(resp);
    }

    /**
     * 同步调用并解析 token 用量，供网关成本计量。
     */
    public LlmResult chatWithUsage(String model, String systemPrompt, String userPrompt) {
        Map<String, String> headers = jsonHeaders(getApiKey(PROVIDER));
        String resp = doPost(CHAT_URL, headers, buildChatBody(model, systemPrompt, userPrompt, false).toString(),
                httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
        return parseLlmResult(resp);
    }

    /**
     * 流式调用（消息模式）：逐段回调 onDelta，末尾解析 usage 得到 token 用量。
     */
    public LlmResult streamChat(String model, List<LlmMessage> messages, Consumer<String> onDelta) {
        String apiKey = getApiKey(PROVIDER);
        JSONObject body = new JSONObject();
        body.set("model", model);
        body.set("stream", true);
        JSONArray arr = new JSONArray();
        if (messages != null) {
            for (LlmMessage m : messages) {
                JSONObject o = new JSONObject();
                o.set("role", m.role());
                o.set("content", m.content());
                arr.add(o);
            }
        }
        body.set("messages", arr);
        JSONObject streamOptions = new JSONObject();
        streamOptions.set("include_usage", true);
        body.set("stream_options", streamOptions);

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(httpClientConfig.getConnectTimeout()))
                .build();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(CHAT_URL))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .timeout(Duration.ofMillis(Math.max(httpClientConfig.getReadTimeout(), 180_000)))
                .build();

        StringBuilder full = new StringBuilder();
        int promptTokens = 0;
        int completionTokens = 0;
        int totalTokens = 0;
        try {
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                throw new BusinessException(500, "DeepSeek 流式调用失败: HTTP " + response.statusCode());
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("data:")) {
                        continue;
                    }
                    String data = line.substring(5).trim();
                    if ("[DONE]".equals(data) || data.isEmpty()) {
                        continue;
                    }
                    try {
                        JSONObject obj = JSONUtil.parseObj(data);
                        JSONArray choices = obj.getJSONArray("choices");
                        if (choices != null && !choices.isEmpty()) {
                            JSONObject delta = choices.getJSONObject(0).getJSONObject("delta");
                            String content = delta == null ? null : delta.getStr("content");
                            if (content != null && !content.isEmpty()) {
                                full.append(content);
                                if (onDelta != null) {
                                    onDelta.accept(content);
                                }
                            }
                        }
                        JSONObject usage = obj.getJSONObject("usage");
                        if (usage != null) {
                            promptTokens = usage.getInt("prompt_tokens", 0);
                            completionTokens = usage.getInt("completion_tokens", 0);
                            totalTokens = usage.getInt("total_tokens", 0);
                        }
                    } catch (Exception ignore) {
                        // 忽略单帧解析异常
                    }
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(500, "DeepSeek 流式调用异常: " + e.getMessage());
        }
        return new LlmResult(full.toString(), promptTokens, completionTokens, totalTokens);
    }

    /**
     * 视觉理解调用：按 OpenAI 兼容的多模态消息格式传入图片（URL 或 base64），
     * 用于图像审核、商品视觉摘要等需要读取画面内容的场景。
     */
    public String chatVision(String model, String systemPrompt, String userPrompt, String image) {
        Map<String, String> headers = jsonHeaders(getApiKey(PROVIDER));
        JSONObject body = new JSONObject();
        body.set("model", model);
        body.set("stream", false);
        body.set("max_tokens", 1200);
        JSONObject thinkingCfg = new JSONObject();
        thinkingCfg.set("type", "disabled");
        body.set("thinking", thinkingCfg);

        JSONArray messages = new JSONArray();
        JSONObject system = new JSONObject();
        system.set("role", "system");
        system.set("content", systemPrompt);
        messages.add(system);

        JSONObject user = new JSONObject();
        user.set("role", "user");
        JSONArray content = new JSONArray();
        JSONObject textPart = new JSONObject();
        textPart.set("type", "text");
        textPart.set("text", userPrompt);
        content.add(textPart);
        JSONObject imagePart = new JSONObject();
        imagePart.set("type", "image_url");
        JSONObject imageUrl = new JSONObject();
        imageUrl.set("url", toImageDataUrl(image));
        imagePart.set("image_url", imageUrl);
        content.add(imagePart);
        user.set("content", content);
        messages.add(user);
        body.set("messages", messages);

        String resp = doPost(CHAT_URL, headers, body.toString(),
                httpClientConfig.getConnectTimeout(), httpClientConfig.getReadTimeout());
        return parseContent(resp);
    }

    /**
     * 将 base64 图片补全为 data URL；已传入 URL 或 data URL 时原样返回。
     */
    private String toImageDataUrl(String image) {
        if (image == null) {
            return "";
        }
        String trimmed = image.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")
                || trimmed.startsWith("data:")) {
            return trimmed;
        }
        String base64 = trimmed.replaceAll("\\s+", "");
        return "data:image/jpeg;base64," + base64;
    }

    public String chatFlash(String system, String user) {
        return chatWithFallback(defaultTextModel, system, user);
    }

    /**
     * 历史命名保留：无模型选择器的功能统一走全局默认模型（默认为 deepseek-v4-flash），
     * 需要指定模型时请使用 {@link #chat(String, String, String)}。
     */
    public String chatPro(String system, String user) {
        return chatWithFallback(defaultTextModel, system, user);
    }

    /**
     * 代码生成等长输出场景：关闭思考并限制输出长度，避免单次请求长时间占用连接被网关 504。
     */
    public String chatFast(String system, String user, int maxTokens) {
        return chatWithFallback(defaultTextModel, system, user, false, maxTokens);
    }

    private String chatWithFallback(String model, String system, String user) {
        return chatWithFallback(model, system, user, false, 0);
    }

    /**
     * 默认模型调用失败时自动切到备用模型重试一次，避免直接向前端返回失败；
     * 走网关的调用由 {@code LlmDispatchService} 统一降级，此处仅覆盖尚未接入网关的功能。
     */
    private String chatWithFallback(String model, String system, String user,
                                    boolean thinking, int maxTokens) {
        try {
            return requireContent(chat(model, system, user, thinking, maxTokens), model);
        } catch (RuntimeException e) {
            if (fallbackTextModel == null || fallbackTextModel.isBlank() || fallbackTextModel.equals(model)) {
                throw e;
            }
            log.warn("默认模型调用失败，降级到备用模型 model={} fallback={}: {}",
                    model, fallbackTextModel, e.getMessage());
            return requireContent(chat(fallbackTextModel, system, user, thinking, maxTokens), fallbackTextModel);
        }
    }

    /**
     * 部分网关关闭思考后会返回空内容，这里视为失败以便触发备用模型重试。
     */
    private String requireContent(String content, String model) {
        if (content == null || content.isBlank()) {
            throw new BusinessException(500, "模型返回内容为空: " + model);
        }
        return content;
    }

    private JSONObject buildChatBody(String model, String systemPrompt, String userPrompt, boolean thinking) {
        JSONObject body = new JSONObject();
        body.set("model", model);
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
        body.set("stream", false);
        if (thinking) {
            JSONObject thinkingCfg = new JSONObject();
            thinkingCfg.set("type", "enabled");
            body.set("thinking", thinkingCfg);
            body.set("reasoning_effort", "high");
        } else {
            // 显式关闭思考：部分网关不传该字段时默认开启思考，会把输出额度消耗在推理上导致正文为空
            JSONObject thinkingCfg = new JSONObject();
            thinkingCfg.set("type", "disabled");
            body.set("thinking", thinkingCfg);
        }
        return body;
    }

    private LlmResult parseLlmResult(String resp) {
        String content = parseContent(resp);
        JSONObject obj = JSONUtil.parseObj(resp);
        int promptTokens = 0;
        int completionTokens = 0;
        int totalTokens = 0;
        JSONObject usage = obj.getJSONObject("usage");
        if (usage != null) {
            promptTokens = usage.getInt("prompt_tokens", 0);
            completionTokens = usage.getInt("completion_tokens", 0);
            totalTokens = usage.getInt("total_tokens", 0);
        }
        return new LlmResult(content, promptTokens, completionTokens, totalTokens);
    }
}
