package com.marketing.generator.integration.llm;

import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.integration.DeepSeekClient;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Consumer;

@Component
public class DeepSeekProvider implements LlmProvider {

    private final DeepSeekClient deepSeekClient;

    public DeepSeekProvider(DeepSeekClient deepSeekClient) {
        this.deepSeekClient = deepSeekClient;
    }

    @Override
    public String provider() {
        return "deepseek";
    }

    @Override
    public String chat(SysLlmModel model, String systemPrompt, String userPrompt) {
        return deepSeekClient.chat(model.getModelName(), systemPrompt, userPrompt);
    }

    @Override
    public LlmResult chatWithUsage(SysLlmModel model, String systemPrompt, String userPrompt) {
        return deepSeekClient.chatWithUsage(model.getModelName(), systemPrompt, userPrompt);
    }

    /**
     * 探活关闭思考模式：健康检查只需要验证连通性，避免 reasoning token 消耗
     */
    @Override
    public LlmResult probe(SysLlmModel model) {
        // 关闭思考模式并限制输出长度，探活只验证连通性
        String content = deepSeekClient.chat(model.getModelName(), "ping", "test", false, 8);
        return LlmResult.ofContent(content);
    }

    @Override
    public LlmResult streamChat(SysLlmModel model, List<LlmMessage> messages, Consumer<String> onDelta) {
        return deepSeekClient.streamChat(model.getModelName(), messages, onDelta);
    }
}
