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
public class PrdResultVO {

    private String title;
    private String content;
    private String requirementAnalysis;
    private List<UserStory> userStories;
    private List<Module> modules;
    private String coreFlow;
    private String acceptanceCriteria;
    /** 可量化的目标指标 */
    private List<String> goals;
    /** 非功能需求：性能、权限、合规、埋点等 */
    private List<String> nonFunctionalRequirements;
    /** 本期不做范围 */
    private List<String> outOfScope;
    /** 埋点与数据指标 */
    private List<String> analytics;
    /** 上线计划与灰度策略 */
    private List<String> launchPlan;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserStory {
        private String id;
        private String title;
        private String description;
        private String priority;
        private String acceptanceCriteria;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Module {
        private String name;
        private String description;
        private List<String> features;
    }
}
