package com.marketing.generator.engine.processor;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.ImageGenParams;
import com.marketing.generator.engine.GenerateContext;
import com.marketing.generator.engine.MarkdownComposer;
import com.marketing.generator.engine.PlatformProcessor;
import com.marketing.generator.engine.XiaohongshuImageFlow;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.integration.MinimaxMediaClient;
import com.marketing.generator.integration.VolcArkImageClient;
import com.marketing.generator.service.ImageDispatchService;
import com.marketing.generator.service.LlmModelService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Component
public class AiImageProcessor implements PlatformProcessor {

    private static final Logger log = LoggerFactory.getLogger(AiImageProcessor.class);

    private final MinimaxMediaClient minimaxMediaClient;
    private final ImageDispatchService imageDispatchService;
    private final LlmModelService llmModelService;

    public AiImageProcessor(MinimaxMediaClient minimaxMediaClient,
                            ImageDispatchService imageDispatchService,
                            LlmModelService llmModelService) {
        this.minimaxMediaClient = minimaxMediaClient;
        this.imageDispatchService = imageDispatchService;
        this.llmModelService = llmModelService;
    }

    @Override
    public String platform() {
        return "AI图片生成";
    }

    @Override
    public GenerateResult process(GenerateContext ctx) {
        String prompt = firstNonBlank(ctx.getImagePrompt(), ctx.getHotTopic(), ctx.getBrand());
        if (prompt == null || prompt.isBlank()) {
            throw new BusinessException(400, "请输入图片描述提示词");
        }

        ImageGenParams params = ctx.getImageParams() != null ? ctx.getImageParams() : ImageGenParams.defaults();
        String referenceImage = ctx.getReferenceImage();
        boolean i2i = referenceImage != null && !referenceImage.isBlank();

        List<String> imageUrls;
        SysLlmModel selected = params.getModel() == null ? null
                : llmModelService.getEnabledByModelName(params.getModel());
        if (selected != null && VolcArkImageClient.PROVIDER.equals(selected.getProvider())) {
            // 火山方舟 Seedream 5.0 pro / flash：单次只出一张，按需循环生成
            imageUrls = generateByVolcArk(selected, prompt, params, i2i ? referenceImage : null);
        } else {
            String json = minimaxMediaClient.generateImage(prompt, params, referenceImage);
            log.info("AI图片生成响应({}): {}", i2i ? "图生图" : "文生图", json);
            imageUrls = XiaohongshuImageFlow.extractImageUrls(json);
            if (imageUrls == null || imageUrls.isEmpty()) {
                String snippet = json == null ? "null" : (json.length() > 300 ? json.substring(0, 300) : json);
                throw new BusinessException(500, "图片生成失败, 响应: " + snippet);
            }
        }

        String mode = i2i ? "图生图" : "文生图";
        String content = MarkdownComposer.compose(
                "已通过「" + mode + "」生成 " + imageUrls.size() + " 张图片。\n\n> 提示词：" + prompt, imageUrls);
        return GenerateResult.builder()
                .platform(ctx.getPlatform())
                .content(content)
                .imageUrls(imageUrls)
                .tags(Collections.emptyList())
                .build();
    }

    /**
     * 火山方舟通道：Seedream 5.0 pro / flash 不支持组图参数，按生成数量逐张调用。
     */
    private List<String> generateByVolcArk(SysLlmModel model, String prompt,
                                           ImageGenParams params, String referenceImage) {
        int count = params.getN() == null || params.getN() < 1 ? 1 : params.getN();
        List<String> urls = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String resp = imageDispatchService.generateImage(
                    model.getCode(), prompt, params.getAspectRatio(), referenceImage);
            List<String> one = XiaohongshuImageFlow.extractImageUrls(resp);
            if (one == null || one.isEmpty()) {
                String snippet = resp == null ? "null" : (resp.length() > 300 ? resp.substring(0, 300) : resp);
                throw new BusinessException(500, "火山方舟图片生成失败, 响应: " + snippet);
            }
            urls.add(one.get(0));
        }
        log.info("火山方舟图片生成完成: model={}, count={}", model.getModelName(), urls.size());
        return urls;
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }
}
