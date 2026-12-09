package com.marketing.generator.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SecurityAuditResultVO {

    private boolean safe;
    private String riskLevel;
    private int riskScore;
    private List<RiskItem> risks;
    private List<FixSuggestion> suggestions;
    private String summary;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RiskItem {
        private String type;
        private String title;
        private String description;
        private String severity;
        private String location;
        /** CWE 编号，如 CWE-89 */
        private String cwe;
        /** OWASP Top 10 分类，如 A03:2021 Injection */
        private String owasp;
        /** 置信度：high/medium/low */
        private String confidence;
        /** 证据：命中的代码片段 */
        private String evidence;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FixSuggestion {
        private String type;
        private String description;
        private String beforeCode;
        private String afterCode;
        private String explanation;
    }
}
