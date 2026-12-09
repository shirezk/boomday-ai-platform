package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 全局搜索结果（按模块分组）
 */
@Data
@NoArgsConstructor
@Schema(description = "全局搜索结果")
public class GlobalSearchResultVO {

    @Schema(description = "匹配到的任务列表")
    private List<TaskItem> tasks = new ArrayList<>();

    @Schema(description = "匹配到的知识库文档列表")
    private List<DocumentItem> documents = new ArrayList<>();

    @Schema(description = "匹配到的提示词模板列表")
    private List<TemplateItem> templates = new ArrayList<>();

    /**
     * 任务搜索结果项
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "任务搜索结果项")
    public static class TaskItem {

        @Schema(description = "任务ID")
        private Long id;

        @Schema(description = "所属模块")
        private String module;

        @Schema(description = "任务类型")
        private String taskType;

        @Schema(description = "目标平台")
        private String platform;

        @Schema(description = "热点话题")
        private String hotTopic;

        @Schema(description = "任务状态")
        private String status;

        @Schema(description = "创建时间")
        private LocalDateTime createTime;
    }

    /**
     * 知识库文档搜索结果项
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "知识库文档搜索结果项")
    public static class DocumentItem {

        @Schema(description = "文档ID")
        private Long id;

        @Schema(description = "文档标题")
        private String title;

        @Schema(description = "文档类型")
        private String docType;

        @Schema(description = "来源URL")
        private String sourceUrl;

        @Schema(description = "创建时间")
        private LocalDateTime createTime;
    }

    /**
     * 提示词模板搜索结果项
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "提示词模板搜索结果项")
    public static class TemplateItem {

        @Schema(description = "模板ID")
        private Long id;

        @Schema(description = "模板编码")
        private String code;

        @Schema(description = "模板名称")
        private String name;

        @Schema(description = "平台/用途")
        private String platform;

        @Schema(description = "所属模块")
        private String module;

        @Schema(description = "类型: Skill/Fallback")
        private String promptType;
    }
}
