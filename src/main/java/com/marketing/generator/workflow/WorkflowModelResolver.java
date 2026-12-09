package com.marketing.generator.workflow;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.SysLlmModelMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 工作流默认模型解析：优先全局默认文本模型，其余按启用状态取排序最前的模型。
 */
@Component
public class WorkflowModelResolver {

    private final SysLlmModelMapper modelMapper;

    @Value("${app.llm.default-model:deepseek-v4-flash}")
    private String defaultTextModel;

    public WorkflowModelResolver(SysLlmModelMapper modelMapper) {
        this.modelMapper = modelMapper;
    }

    public String textModelCode() {
        if (StringUtils.hasText(defaultTextModel)) {
            SysLlmModel model = modelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                    .eq(SysLlmModel::getCode, defaultTextModel)
                    .eq(SysLlmModel::getEnabled, 1)
                    .last("LIMIT 1"));
            if (model != null) {
                return model.getCode();
            }
        }
        SysLlmModel fallback = firstEnabled("text");
        if (fallback == null) {
            throw new WorkflowStepException("MODEL_MISSING", "未配置可用的文本模型", false);
        }
        return fallback.getCode();
    }

    public String imageModelCode() {
        SysLlmModel model = firstEnabled("image");
        if (model == null) {
            throw new WorkflowStepException("MODEL_MISSING", "未配置可用的图片模型", false);
        }
        return model.getCode();
    }

    public SysLlmModel videoModel() {
        SysLlmModel model = firstEnabled("video");
        if (model == null) {
            throw new WorkflowStepException("MODEL_MISSING", "未配置可用的视频模型", false);
        }
        return model;
    }

    public String voiceId(String requested) {
        return StringUtils.hasText(requested) ? requested : "mimo_default";
    }

    /**
     * 步骤类型依赖的模型类型，不需要大模型的步骤返回 null。
     */
    public static String requiredModelType(String stepType) {
        if (stepType == null) {
            return null;
        }
        return switch (stepType) {
            case "TEXT_GENERATE", "VIDEO_SCRIPT" -> "text";
            case "IMAGE_GENERATE" -> "image";
            case "VIDEO_GENERATE" -> "video";
            default -> null;
        };
    }

    /**
     * 指定类型模型是否可用：报价、创建与执行阶段据此标记或阻断步骤。
     */
    public boolean available(String modelType) {
        if (!StringUtils.hasText(modelType)) {
            return true;
        }
        if ("text".equals(modelType) && StringUtils.hasText(defaultTextModel)) {
            SysLlmModel model = modelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                    .eq(SysLlmModel::getCode, defaultTextModel)
                    .eq(SysLlmModel::getEnabled, 1)
                    .last("LIMIT 1"));
            if (model != null) {
                return true;
            }
        }
        return firstEnabled(modelType) != null;
    }

    private SysLlmModel firstEnabled(String modelType) {
        return modelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                .eq(SysLlmModel::getModelType, modelType)
                .eq(SysLlmModel::getEnabled, 1)
                .orderByAsc(SysLlmModel::getSortOrder)
                .orderByAsc(SysLlmModel::getId)
                .last("LIMIT 1"));
    }
}
