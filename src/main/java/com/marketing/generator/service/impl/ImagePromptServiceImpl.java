package com.marketing.generator.service.impl;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.LlmModelOptionVO;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.ImagePromptService;
import com.marketing.generator.service.LlmDispatchService;
import com.marketing.generator.service.LlmModelService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.PromptTemplateService;
import com.marketing.generator.service.UserLlmService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * AI 代写生图提示词服务实现。
 *
 * <p>将用户的中文/简单描述转化为专业的英文生图 prompt，适配 MiniMax image-01 模型。</p>
 *
 * <p>流程：</p>
 * <ol>
 *   <li>选择用户可用的 text 类型 LLM 模型，无则回退到系统默认 text 模型</li>
 *   <li>校验模型权限并扣除积分</li>
 *   <li>读取 image_prompt_writer_skill 作为 system prompt</li>
 *   <li>调用 LLM 生成英文 prompt 并清洗返回内容</li>
 * </ol>
 */
@Slf4j
@Service
public class ImagePromptServiceImpl implements ImagePromptService {

    private static final String PROMPT_CODE = "image_prompt_writer_skill";
    private static final String DEDUCT_REMARK = "AI代写生图提示词";
    private static final String MODULE = "marketing";
    private static final String FEATURE_CODE = "image:generate";

    private final LlmDispatchService llmDispatchService;
    private final PromptTemplateService promptTemplateService;
    private final PointsService pointsService;
    private final LlmModelService llmModelService;
    private final UserLlmService userLlmService;
    private final FeaturePointsService featurePointsService;

    public ImagePromptServiceImpl(LlmDispatchService llmDispatchService,
                                  PromptTemplateService promptTemplateService,
                                  PointsService pointsService,
                                  LlmModelService llmModelService,
                                  UserLlmService userLlmService,
                                  FeaturePointsService featurePointsService) {
        this.llmDispatchService = llmDispatchService;
        this.promptTemplateService = promptTemplateService;
        this.pointsService = pointsService;
        this.llmModelService = llmModelService;
        this.userLlmService = userLlmService;
        this.featurePointsService = featurePointsService;
    }

    @Override
    public String generateImagePrompt(String userDescription, Long userId) {
        if (userDescription == null || userDescription.isBlank()) {
            throw new BusinessException(400, "生图描述不能为空");
        }

        // 1. 选择用户可用的 text 类型 LLM 模型，无则取系统默认 text 模型
        String modelCode = selectTextModelCode(userId);
        if (modelCode == null) {
            throw new BusinessException(500, "未配置可用的文本模型");
        }

        // 2. 校验模型权限（权限不足会抛出 BusinessException）
        userLlmService.checkModelAccess(userId, modelCode);

        // 3. 查询模型配置并扣除积分（按功能编码 image:generate 统一计费；无关联任务，taskId 传 null）
        SysLlmModel modelConfig = llmModelService.getEnabledByCode(modelCode);
        if (modelConfig == null) {
            throw new BusinessException(500, "模型未配置或未启用: " + modelCode);
        }
        if (!featurePointsService.isFeatureEnabled(FEATURE_CODE)) {
            throw new BusinessException(403, "该功能暂未开放");
        }
        int pointsCost = featurePointsService.getCost(FEATURE_CODE);
        if (pointsCost > 0) {
            pointsService.deduct(userId, pointsCost, null, FEATURE_CODE, DEDUCT_REMARK, MODULE);
        }

        // 4. 读取 image_prompt_writer_skill 作为 system prompt
        String systemPrompt = promptTemplateService.getPrompt(PROMPT_CODE);
        if (systemPrompt == null || systemPrompt.isBlank()) {
            throw new BusinessException(500, "生图提示词技能未配置: " + PROMPT_CODE);
        }

        // 5. 调用 LLM 生成英文 prompt
        String response = llmDispatchService.chat(modelCode, systemPrompt, userDescription);

        // 6. 清洗返回内容：去除 markdown 代码块标记与首尾空白
        return cleanPrompt(response);
    }

    /**
     * 选择用户可用的第一个 text 类型模型；用户无可选模型时回退到系统默认 text 模型。
     */
    private String selectTextModelCode(Long userId) {
        try {
            List<LlmModelOptionVO> models = userLlmService.getAvailableModels(userId);
            if (models != null && !models.isEmpty()) {
                return models.get(0).getCode();
            }
        } catch (Exception e) {
            log.warn("获取用户可用文本模型失败 userId={}: {}", userId, e.getMessage());
        }
        // 回退到系统默认 text 模型
        try {
            List<SysLlmModel> defaults = llmModelService.getEnabledByType("text");
            if (defaults != null && !defaults.isEmpty()) {
                return defaults.get(0).getCode();
            }
        } catch (Exception e) {
            log.warn("获取系统默认文本模型失败: {}", e.getMessage());
        }
        return null;
    }

    /**
     * 清洗 LLM 返回内容：去除 markdown 代码块包裹（```text / ```prompt / ``` 等语言标记）与首尾空白。
     */
    private String cleanPrompt(String response) {
        if (response == null) {
            return "";
        }
        String cleaned = response.trim();
        // 去除开头的代码块标记（可能带语言标识，如 ```text、```prompt、```english）
        cleaned = cleaned.replaceAll("(?si)^```[a-zA-Z]*\\s*", "");
        // 去除结尾的代码块标记
        cleaned = cleaned.replaceAll("(?si)```\\s*$", "");
        return cleaned.trim();
    }
}
