package com.marketing.generator.engine;

import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.entity.GenTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

/**
 * 营销模块处理器，适配现有 GenerationEngine 营销生成流程
 */
@Component
public class MarketingModuleProcessor implements ModuleProcessor {

    private static final Logger log = LoggerFactory.getLogger(MarketingModuleProcessor.class);

    private final GenerationEngine generationEngine;

    public MarketingModuleProcessor(@Lazy GenerationEngine generationEngine) {
        this.generationEngine = generationEngine;
    }

    @Override
    public String supportedModule() {
        return "marketing";
    }

    @Override
    public void process(GenTask task) {
        log.info("营销模块处理任务, taskId={}, platform={}", task.getId(), task.getPlatform());
        GenerateRequest req = toRequest(task);
        GenerateResult result = generationEngine.generate(req, task.getUserId());
        if (result == null) {
            log.warn("营销模块生成结果为空, taskId={}", task.getId());
        } else {
            log.info("营销模块生成完成, taskId={}, platform={}", task.getId(), req.getPlatform());
        }
    }

    private GenerateRequest toRequest(GenTask task) {
        GenerateRequest req = new GenerateRequest();
        req.setModule(task.getModule() != null ? task.getModule() : "marketing");
        req.setTaskType(task.getTaskType());
        req.setBrand(task.getBrand());
        req.setBrandId(task.getBrandId());
        req.setTemplateId(task.getTemplateId());
        req.setBrandContext(BrandPromptContext.format(task.getBrandSnapshot()));
        req.setPlatform(task.getPlatform());
        req.setHotTopic(task.getHotTopic());
        req.setVideoModel(task.getVideoModel());
        req.setWithImage(task.getWithImage() != null && task.getWithImage() == 1);
        req.setLlmModel(task.getLlmModel());
        req.setUserPrompt(task.getUserPrompt());
        req.setImagePrompt(task.getImagePrompt());
        return req;
    }
}
