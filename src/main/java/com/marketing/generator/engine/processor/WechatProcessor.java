package com.marketing.generator.engine.processor;

import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.engine.GenerateContext;
import com.marketing.generator.engine.OutputFormatter;
import com.marketing.generator.engine.PlatformProcessor;
import com.marketing.generator.engine.PromptComposer;
import com.marketing.generator.service.LlmDispatchService;
import org.springframework.stereotype.Component;

@Component
public class WechatProcessor implements PlatformProcessor {

    private final LlmDispatchService llmDispatchService;
    private final PromptComposer promptComposer;

    public WechatProcessor(LlmDispatchService llmDispatchService, PromptComposer promptComposer) {
        this.llmDispatchService = llmDispatchService;
        this.promptComposer = promptComposer;
    }

    @Override
    public String platform() {
        return "微信公众号";
    }

    @Override
    public GenerateResult process(GenerateContext ctx) {
        String[] su = promptComposer.compose(ctx);
        String content = llmDispatchService.chat(ctx.getLlmModel(), su[0], su[1]);
        String formatted = OutputFormatter.format("微信公众号", content, ctx.getBrand());
        return GenerateResult.builder()
                .platform(ctx.getPlatform())
                .content(formatted)
                .build();
    }
}
