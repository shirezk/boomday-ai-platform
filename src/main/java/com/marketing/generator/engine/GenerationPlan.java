package com.marketing.generator.engine;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 草稿生成计划。借鉴 AiToEarn GenerationPlan, 维护有序步骤列表与依赖关系,
 * 支持按依赖顺序逐步执行 (nextExecutableStep) 与进度统计 (progressPercent)。
 */
@Data
@Schema(description = "生成计划")
public class GenerationPlan {

    @Schema(description = "步骤列表(按依赖顺序)")
    private List<GenerationStep> steps = new ArrayList<>();

    @Schema(description = "目标平台")
    private List<String> targetPlatforms = new ArrayList<>();

    @Schema(description = "内容类型: image/video/text/mixed")
    private String contentType = "text";

    @Schema(description = "用户需求")
    private List<String> requirements = new ArrayList<>();

    @Schema(description = "计划创建时间")
    private LocalDateTime createdAt;

    public GenerationPlan() {
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 添加步骤并返回其索引。
     */
    public int addStep(GenerationStep step) {
        steps.add(step);
        return steps.size() - 1;
    }

    /**
     * 获取可执行的下一步(依赖已完成的)。返回首个未完成且依赖全部满足的步骤;
     * 若全部完成或无可执行步骤, 返回 null。
     */
    public GenerationStep nextExecutableStep() {
        for (int i = 0; i < steps.size(); i++) {
            GenerationStep step = steps.get(i);
            if (step.isCompleted()) {
                continue;
            }
            boolean depsMet = step.getDependencies().stream().allMatch(idx ->
                    idx != null && idx >= 0 && idx < steps.size() && steps.get(idx).isCompleted());
            if (depsMet) {
                return step;
            }
        }
        return null;
    }

    /**
     * 是否全部完成。
     */
    public boolean isCompleted() {
        if (steps.isEmpty()) {
            return true;
        }
        return steps.stream().allMatch(GenerationStep::isCompleted);
    }

    /**
     * 完成进度百分比。
     */
    public int progressPercent() {
        if (steps.isEmpty()) {
            return 0;
        }
        long completed = steps.stream().filter(GenerationStep::isCompleted).count();
        return (int) (completed * 100 / steps.size());
    }
}
