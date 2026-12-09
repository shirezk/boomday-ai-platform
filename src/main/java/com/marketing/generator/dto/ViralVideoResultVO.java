package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "爆款视频拆解与创作结果")
public class ViralVideoResultVO {

    @Schema(description = "拆解报告")
    private AnalysisReport analysis;

    @Schema(description = "新文案版本列表(2-3版)")
    private List<ScriptVersion> scripts;

    @Data
    @Schema(description = "爆款方法论拆解报告")
    public static class AnalysisReport {
        @Schema(description = "开头钩子分析")
        private String hookAnalysis;

        @Schema(description = "文案结构分析")
        private String structureAnalysis;

        @Schema(description = "表达风格分析")
        private String styleAnalysis;

        @Schema(description = "时长节奏分析")
        private String rhythmAnalysis;

        @Schema(description = "爆款要素(前3-5个)")
        private List<String> viralFactors;

        @Schema(description = "可复用的规律")
        private String reusablePatterns;
    }

    @Data
    @Schema(description = "文案版本")
    public static class ScriptVersion {
        @Schema(description = "版本标识: A/B/C")
        private String version;

        @Schema(description = "风格描述")
        private String style;

        @Schema(description = "完整文案内容")
        private String content;

        @Schema(description = "总字数")
        private Integer wordCount;

        @Schema(description = "预计时长(秒)")
        private Integer estimatedDuration;

        @Schema(description = "亮点: 开头钩子")
        private String highlightHook;

        @Schema(description = "亮点: 金句")
        private String highlightQuote;

        @Schema(description = "视频提示词(英文,适配视频生成模型)")
        private String videoPrompt;
    }
}
