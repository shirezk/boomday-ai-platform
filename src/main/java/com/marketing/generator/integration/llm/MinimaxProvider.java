package com.marketing.generator.integration.llm;

import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.integration.MimoClient;
import org.springframework.stereotype.Component;

@Component
public class MinimaxProvider implements LlmProvider {

    private final MimoClient mimoClient;

    public MinimaxProvider(MimoClient mimoClient) {
        this.mimoClient = mimoClient;
    }

    @Override
    public String provider() {
        return "minimax_llm";
    }

    @Override
    public String chat(SysLlmModel model, String systemPrompt, String userPrompt) {
        return mimoClient.chat(model.getModelName(), systemPrompt, userPrompt);
    }
}
