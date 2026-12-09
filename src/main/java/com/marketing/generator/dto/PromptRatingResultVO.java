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
@Schema(description = "提示词评分结果")
public class PromptRatingResultVO {

    @Schema(description = "提示词ID")
    private Long promptId;

    @Schema(description = "提示词名称")
    private String promptName;

    @Schema(description = "总分（0-100）")
    private Integer totalScore;

    @Schema(description = "等级：S/A/B/C/D")
    private String grade;

    @Schema(description = "维度评分")
    private List<DimensionScore> dimensions;

    @Schema(description = "优点")
    private List<String> strengths;

    @Schema(description = "不足")
    private List<String> weaknesses;

    @Schema(description = "优化建议")
    private List<String> suggestions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "维度评分")
    public static class DimensionScore {
        @Schema(description = "维度名：clarity/effectiveness/reusability/structure/completeness")
        private String name;

        @Schema(description = "中文名称")
        private String label;

        @Schema(description = "得分（0-100）")
        private Integer score;

        @Schema(description = "评语")
        private String comment;

        @Schema(description = "评分依据：引用的原文片段")
        private String evidence;
    }
}