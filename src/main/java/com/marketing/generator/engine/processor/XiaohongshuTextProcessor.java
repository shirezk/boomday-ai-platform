package com.marketing.generator.engine.processor;

import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.engine.GenerateContext;
import com.marketing.generator.engine.MarkdownComposer;
import com.marketing.generator.engine.OutputFormatter;
import com.marketing.generator.engine.PlatformProcessor;
import com.marketing.generator.engine.PromptComposer;
import com.marketing.generator.engine.XiaohongshuImageFlow;
import com.marketing.generator.engine.XiaohongshuImageFlow.ImageGenResult;
import com.marketing.generator.service.LlmDispatchService;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

@Component
public class XiaohongshuTextProcessor implements PlatformProcessor {

    private final LlmDispatchService llmDispatchService;
    private final XiaohongshuImageFlow xiaohongshuImageFlow;
    private final PromptComposer promptComposer;

    public XiaohongshuTextProcessor(LlmDispatchService llmDispatchService, XiaohongshuImageFlow xiaohongshuImageFlow, PromptComposer promptComposer) {
        this.llmDispatchService = llmDispatchService;
        this.xiaohongshuImageFlow = xiaohongshuImageFlow;
        this.promptComposer = promptComposer;
    }

    @Override
    public String platform() {
        return "小红书";
    }

    @Override
    public GenerateResult process(GenerateContext ctx) {
        String[] su = promptComposer.compose(ctx);
        String content = llmDispatchService.chat(ctx.getLlmModel(), su[0], su[1]);
        String formatted = OutputFormatter.format("小红书", content, ctx.getBrand());

        if (!Boolean.TRUE.equals(ctx.getWithImage())) {
            return GenerateResult.builder()
                    .platform(ctx.getPlatform())
                    .content(formatted)
                    .imageUrls(Collections.emptyList())
                    .build();
        }

        XiaohongshuImageFlow.ImageGenResult imageResult = xiaohongshuImageFlow.generateImagesWithDetail(
                ctx.getLlmModel(), formatted, ctx.getImageParams());
        List<String> imageUrls = imageResult.getUrls();
        if (imageUrls == null || imageUrls.isEmpty()) {
            String notice = imageResult.getErrorMsg() != null
                    ? "\n\n> ⚠️ 图片生成失败：" + imageResult.getErrorMsg()
                    : "";
            return GenerateResult.builder()
                    .platform(ctx.getPlatform())
                    .content(formatted + notice)
                    .imageUrls(Collections.emptyList())
                    .build();
        }

        String composed = MarkdownComposer.compose(formatted, imageUrls);
        return GenerateResult.builder()
                .platform(ctx.getPlatform())
                .content(composed)
                .imageUrls(imageUrls)
                .build();
    }
}
