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
@Schema(description = "代码重构建议结果")
public class CodeRefactorResultVO {

    @Schema(description = "原始代码")
    private String originalCode;

    @Schema(description = "重构后的代码")
    private String refactoredCode;

    @Schema(description = "重构等级：none/simple/medium/major")
    private String refactorLevel;

    @Schema(description = "重构摘要")
    private String summary;

    @Schema(description = "重构建议列表")
    private List<RefactorSuggestion> suggestions;

    @Schema(description = "重构收益")
    private List<String> benefits;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "重构建议")
    public static class RefactorSuggestion {
        @Schema(description = "建议类型：extract_method/extract_class/rename/variable_improve/method_improve/architecture/other")
        private String type;

        @Schema(description = "优先级：high/medium/low")
        private String priority;

        @Schema(description = "建议标题")
        private String title;

        @Schema(description = "详细说明")
        private String description;

        @Schema(description = "重构前代码片段")
        private String before;

        @Schema(description = "重构后代码片段")
        private String after;

        @Schema(description = "预期收益")
        private String benefit;
    }
}