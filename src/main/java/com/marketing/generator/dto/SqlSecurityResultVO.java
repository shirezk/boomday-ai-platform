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
@Schema(description = "SQL安全审计结果")
public class SqlSecurityResultVO {

    @Schema(description = "原始SQL")
    private String originalSql;

    @Schema(description = "是否安全")
    private Boolean isSafe;

    @Schema(description = "风险等级：safe/low/medium/high/critical")
    private String riskLevel;

    @Schema(description = "风险评分（0-100）")
    private Integer riskScore;

    @Schema(description = "风险列表")
    private List<SecurityRisk> risks;

    @Schema(description = "安全建议")
    private List<String> suggestions;

    @Schema(description = "安全修复后的SQL")
    private String safeSql;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "安全风险")
    public static class SecurityRisk {
        @Schema(description = "风险类型：sql_injection/data_leakage/privilege_escalation/destructive/performance")
        private String type;

        @Schema(description = "风险级别：low/medium/high/critical")
        private String level;

        @Schema(description = "风险名称")
        private String name;

        @Schema(description = "风险描述")
        private String description;

        @Schema(description = "风险位置（SQL片段）")
        private String location;

        @Schema(description = "修复建议")
        private String fixSuggestion;
    }
}