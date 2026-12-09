package com.marketing.generator.integration.llm;

import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.integration.XiaomiMimoClient;
import org.springframework.stereotype.Component;

@Component
public class XiaomiMimoProvider implements LlmProvider {

    private final XiaomiMimoClient xiaomiMimoClient;

    public XiaomiMimoProvider(XiaomiMimoClient xiaomiMimoClient) {
        this.xiaomiMimoClient = xiaomiMimoClient;
    }

    @Override
    public String provider() {
        return "xiaomi_mimo";
    }

    @Override
    public String chat(SysLlmModel model, String systemPrompt, String userPrompt) {
        return xiaomiMimoClient.chat(model.getModelName(), systemPrompt, userPrompt);
    }
}
