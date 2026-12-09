package com.marketing.generator.engine;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 草稿生成规划器。借鉴 AiToEarn GenerationPlanner: 根据用户 prompt 与目标平台,
 * 解析内容类型(text/image/video/mixed)并产出按依赖顺序的 {@link GenerationPlan}。
 *
 * <p>当前实现不调用 LLM, 仅依据关键词与显式 contentType 进行规则化规划,
 * 输出结构可被 GenerationEngine 逐步执行或被前端用于可视化进度。</p>
 */
@Slf4j
@Component
public class GenerationPlanner {

    public static final String CONTENT_TYPE_TEXT = "text";
    public static final String CONTENT_TYPE_IMAGE = "image";
    public static final String CONTENT_TYPE_VIDEO = "video";
    public static final String CONTENT_TYPE_MIXED = "mixed";

    private static final List<String> SUPPORTED_TYPES = Arrays.asList(
            CONTENT_TYPE_TEXT, CONTENT_TYPE_IMAGE, CONTENT_TYPE_VIDEO, CONTENT_TYPE_MIXED);

    private final PlatformConfig platformConfig;

    public GenerationPlanner(PlatformConfig platformConfig) {
        this.platformConfig = platformConfig;
    }

    /**
     * 根据用户输入和目标平台生成计划。
     *
     * @param prompt          用户原始输入
     * @param targetPlatforms 目标平台代码列表(如 rednote / douyin)
     * @param contentType      内容类型; 为空时由 prompt 自动识别
     * @return 已构建好的 GenerationPlan
     */
    public GenerationPlan plan(String prompt, List<String> targetPlatforms, String contentType) {
        GenerationPlan plan = new GenerationPlan();
        plan.setTargetPlatforms(targetPlatforms != null ? new ArrayList<>(targetPlatforms) : new ArrayList<>());

        String resolvedType = resolveContentType(prompt, contentType);
        plan.setContentType(resolvedType);

        if (prompt != null && !prompt.isBlank()) {
            plan.getRequirements().add(prompt.trim());
        }

        switch (resolvedType) {
            case CONTENT_TYPE_IMAGE:
                buildImagePlan(plan);
                break;
            case CONTENT_TYPE_VIDEO:
                buildVideoPlan(plan);
                break;
            case CONTENT_TYPE_MIXED:
                buildMixedPlan(plan);
                break;
            case CONTENT_TYPE_TEXT:
            default:
                buildTextPlan(plan);
                break;
        }

        applyPlatformConstraints(plan);
        log.debug("GenerationPlan created: type={}, steps={}, platforms={}",
                resolvedType, plan.getSteps().size(), plan.getTargetPlatforms());
        return plan;
    }

    /**
     * 基于现有计划重新规划: 解析 newPrompt 内容类型, 将对应步骤追加到现有 plan 末尾。
     * 现有已完成步骤与需求保留, 新步骤依赖关系仅在新步骤内部相互表达。
     */
    public GenerationPlan replan(GenerationPlan existing, String newPrompt) {
        if (existing == null) {
            return plan(newPrompt, Collections.emptyList(), null);
        }
        String subType = resolveContentType(newPrompt, null);

        switch (subType) {
            case CONTENT_TYPE_IMAGE:
                appendImageSteps(existing);
                break;
            case CONTENT_TYPE_VIDEO:
                appendVideoSteps(existing);
                break;
            case CONTENT_TYPE_MIXED:
                appendMixedSteps(existing);
                break;
            default:
                appendTextSteps(existing);
                break;
        }
        if (newPrompt != null && !newPrompt.isBlank()) {
            existing.getRequirements().add("[replan] " + newPrompt.trim());
        }
        applyPlatformConstraints(existing);
        return existing;
    }

    // ===== 内容类型识别 =====

    private String resolveContentType(String prompt, String explicit) {
        if (explicit != null && SUPPORTED_TYPES.contains(explicit.toLowerCase(Locale.ROOT))) {
            return explicit.toLowerCase(Locale.ROOT);
        }
        if (prompt == null || prompt.isBlank()) {
            return CONTENT_TYPE_TEXT;
        }
        String lower = prompt.toLowerCase(Locale.ROOT);
        boolean hasImage = containsAny(lower, "图片", "image", "配图", "海报");
        boolean hasVideo = containsAny(lower, "视频", "video", "短片", "vlog", "mv");
        if (hasImage && hasVideo) {
            return CONTENT_TYPE_MIXED;
        }
        if (hasVideo) {
            return CONTENT_TYPE_VIDEO;
        }
        if (hasImage) {
            return CONTENT_TYPE_IMAGE;
        }
        return CONTENT_TYPE_TEXT;
    }

    private boolean containsAny(String text, String... keys) {
        for (String k : keys) {
            if (text.contains(k)) {
                return true;
            }
        }
        return false;
    }

    // ===== 步骤模板 =====

    private void buildTextPlan(GenerationPlan plan) {
        appendTextSteps(plan);
    }

    private void appendTextSteps(GenerationPlan plan) {
        int titleIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_TITLE, "生成标题"));
        int bodyIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_BODY, "生成正文").dependsOn(titleIdx));
        plan.addStep(step(GenerationStep.StepType.GENERATE_TAGS, "生成标签").dependsOn(titleIdx).dependsOn(bodyIdx));
    }

    private void buildImagePlan(GenerationPlan plan) {
        appendImageSteps(plan);
    }

    private void appendImageSteps(GenerationPlan plan) {
        int titleIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_TITLE, "生成标题"));
        int imageIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_IMAGE, "生成配图").dependsOn(titleIdx));
        int bodyIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_BODY, "生成正文").dependsOn(titleIdx));
        plan.addStep(step(GenerationStep.StepType.GENERATE_TAGS, "生成标签")
                .dependsOn(titleIdx).dependsOn(imageIdx).dependsOn(bodyIdx));
    }

    private void buildVideoPlan(GenerationPlan plan) {
        appendVideoSteps(plan);
    }

    private void appendVideoSteps(GenerationPlan plan) {
        int titleIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_TITLE, "生成标题"));
        int scriptIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_SCRIPT, "生成视频脚本").dependsOn(titleIdx));
        int videoIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_VIDEO, "生成视频").dependsOn(scriptIdx));
        int descIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_DESCRIPTION, "生成视频描述").dependsOn(videoIdx));
        plan.addStep(step(GenerationStep.StepType.GENERATE_TAGS, "生成标签")
                .dependsOn(titleIdx).dependsOn(descIdx));
    }

    private void buildMixedPlan(GenerationPlan plan) {
        appendMixedSteps(plan);
    }

    private void appendMixedSteps(GenerationPlan plan) {
        int titleIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_TITLE, "生成标题"));
        int bodyIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_BODY, "生成正文").dependsOn(titleIdx));
        int imageIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_IMAGE, "生成配图").dependsOn(titleIdx));
        int scriptIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_SCRIPT, "生成视频脚本").dependsOn(titleIdx));
        int videoIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_VIDEO, "生成视频").dependsOn(scriptIdx));
        int descIdx = plan.addStep(step(GenerationStep.StepType.GENERATE_DESCRIPTION, "生成视频描述").dependsOn(videoIdx));
        plan.addStep(step(GenerationStep.StepType.GENERATE_TAGS, "生成标签")
                .dependsOn(titleIdx).dependsOn(bodyIdx).dependsOn(imageIdx).dependsOn(descIdx));
    }

    private GenerationStep step(GenerationStep.StepType type, String title) {
        return new GenerationStep(type, title);
    }

    /**
     * 在每个步骤上注入平台特定配置描述(便于 GenerationEngine 按平台裁剪输出)。
     */
    private void applyPlatformConstraints(GenerationPlan plan) {
        if (plan.getTargetPlatforms() == null || plan.getTargetPlatforms().isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String code : plan.getTargetPlatforms()) {
            PlatformConfigItem cfg = platformConfig.getConfig(code);
            if (cfg == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append(code).append(":title<=").append(cfg.getMaxTitleLength())
                    .append(",body<=").append(cfg.getMaxBodyLength())
                    .append(",tags<=").append(cfg.getTagsMax());
            if (cfg.getImageRatio() != null) {
                sb.append(",ratio=").append(cfg.getImageRatio());
            }
            if (cfg.getVideoMaxDuration() != null) {
                sb.append(",video<=").append(cfg.getVideoMaxDuration()).append("s");
            }
        }
        String platformSpecific = sb.toString();
        if (!platformSpecific.isEmpty()) {
            for (GenerationStep s : plan.getSteps()) {
                if (s.getPlatformSpecific() == null) {
                    s.setPlatformSpecific(platformSpecific);
                }
            }
        }
    }
}
