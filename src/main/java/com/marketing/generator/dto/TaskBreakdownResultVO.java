package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "任务拆解结果")
public class TaskBreakdownResultVO {

    @Schema(description = "任务标题")
    private String taskTitle;

    @Schema(description = "任务概述")
    private String summary;

    @Schema(description = "拆解的子任务列表")
    private List<SubTask> subTasks;

    @Schema(description = "建议的执行顺序")
    private String executionOrder;

    @Schema(description = "预估总时间")
    private String estimatedDuration;

    @Schema(description = "所需技能/工具")
    private List<String> requiredSkills;

    @Schema(description = "注意事项")
    private List<String> notes;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "子任务")
    public static class SubTask {
        @Schema(description = "子任务ID，如 T1")
        private String id;

        @Schema(description = "序号")
        private Integer step;

        @Schema(description = "子任务名称")
        private String name;

        @Schema(description = "详细描述")
        private String description;

        @Schema(description = "预估时间")
        private String estimatedTime;

        @Schema(description = "难度：easy/medium/hard")
        private String difficulty;

        @Schema(description = "依赖的子任务ID列表")
        private List<String> dependencies;

        @Schema(description = "完成标准")
        private String completionCriteria;

        @Schema(description = "风险或注意事项")
        private String risks;
    }
}