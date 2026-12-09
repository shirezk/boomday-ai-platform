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
@Schema(description = "小红书发布前质检结果")
public class XhsReviewResult {

    @Schema(description = "综合得分 0-100")
    private Integer overallScore;

    @Schema(description = "是否命中硬性红线")
    private Boolean blocked;

    @Schema(description = "一句话结论")
    private String summary;

    private TitleReview title;

    private ComplianceReview compliance;

    private HumanizeReview humanize;

    private QualityReview quality;

    private TagReview tag;

    @Schema(description = "优化建议")
    private List<String> suggestions;

    @Schema(description = "做得好的地方")
    private List<String> highlights;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "标题五维评分")
    public static class TitleReview {
        private Integer score;
        private Integer length;
        private List<DimensionScore> dimensions;
        private List<String> issues;
        private List<String> rewrites;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DimensionScore {
        private String name;
        private Integer score;
        private Integer max;
        private String comment;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "平台合规检查")
    public static class ComplianceReview {
        private Boolean blocked;
        @Schema(description = "pass/warn/block")
        private String level;
        private List<Hit> hits;
        private List<String> safeCtas;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Hit {
        private String word;
        @Schema(description = "违规类型")
        private String type;
        private String suggestion;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "去AI痕迹检查")
    public static class HumanizeReview {
        private Integer score;
        private List<String> issues;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "内容质量快检")
    public static class QualityReview {
        private Integer passed;
        private Integer total;
        private List<CheckItem> checklist;
        private Integer ces;
        private String formatType;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CheckItem {
        private String name;
        private Boolean passed;
        private String tip;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "标签检查")
    public static class TagReview {
        private Integer count;
        private Boolean passed;
        private String advice;
        private Boolean hasAiLabel;
    }
}
