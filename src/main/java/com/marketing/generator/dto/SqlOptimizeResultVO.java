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
@Schema(description = "SQL优化结果")
public class SqlOptimizeResultVO {

    @Schema(description = "原始SQL")
    private String originalSql;

    @Schema(description = "优化后的SQL")
    private String optimizedSql;

    @Schema(description = "优化建议列表")
    private List<OptimizationTip> tips;

    @Schema(description = "性能预估提升百分比")
    private Integer performanceImprovementPercent;

    @Schema(description = "索引建议")
    private List<IndexSuggestion> indexSuggestions;

    @Schema(description = "执行计划分析")
    private String executionPlanAnalysis;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "优化建议")
    public static class OptimizationTip {
        @Schema(description = "类型：index/rewrite/structure/other")
        private String type;
        @Schema(description = "级别：high/medium/low")
        private String level;
        @Schema(description = "标题")
        private String title;
        @Schema(description = "详细说明")
        private String description;
        @Schema(description = "优化前代码片段")
        private String before;
        @Schema(description = "优化后代码片段")
        private String after;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "索引建议")
    public static class IndexSuggestion {
        @Schema(description = "表名")
        private String tableName;
        @Schema(description = "索引列")
        private String columns;
        @Schema(description = "索引类型：BTREE/HASH/FULLTEXT")
        private String indexType;
        @Schema(description = "建议理由")
        private String reason;
        @Schema(description = "建索引SQL")
        private String createIndexSql;
    }
}