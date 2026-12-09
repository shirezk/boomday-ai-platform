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
@Schema(description = "内容优化结果")
public class ContentOptimizeResultVO {

    @Schema(description = "原始内容")
    private String originalContent;

    @Schema(description = "优化后的内容（Markdown格式）")
    private String optimizedContent;

    @Schema(description = "优化摘要")
    private String summary;

    @Schema(description = "优化项列表")
    private List<Optimization> optimizations;

    @Schema(description = "可读性评分（0-100）")
    private Integer readabilityScore;

    @Schema(description = "优化建议")
    private List<String> suggestions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "优化项")
    public static class Optimization {
        @Schema(description = "类型：structure/formatting/copywriting/seo")
        private String type;

        @Schema(description = "优化项标题")
        private String title;

        @Schema(description = "详细说明")
        private String description;

        @Schema(description = "优化前片段")
        private String before;

        @Schema(description = "优化后片段")
        private String after;
    }
}