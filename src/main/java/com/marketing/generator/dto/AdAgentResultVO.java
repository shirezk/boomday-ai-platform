package com.marketing.generator.dto;

import lombok.Data;

import java.util.List;

/**
 * 广告素材生成 Agent 结果
 * 包含 Agent 的执行轨迹(steps)与最终产出的完整广告素材包。
 */
@Data
public class AdAgentResultVO {

    private Long taskId;

    private String productName;

    private String targetAudience;

    private List<AgentStep> steps;

    private DemandInsight demand;

    private CreativeStrategy strategy;

    private List<String> adCopies;

    private String videoScript;

    private List<StoryboardShot> storyboard;

    private String videoPrompt;

    private List<String> deliverySuggestions;

    @Data
    public static class AgentStep {
        private int index;
        private String name;
        private String status;
        private String summary;

        public AgentStep() {
        }

        public AgentStep(int index, String name, String status, String summary) {
            this.index = index;
            this.name = name;
            this.status = status;
            this.summary = summary;
        }
    }

    @Data
    public static class DemandInsight {
        private String coreProblem;
        private String audiencePortrait;
        private List<String> painPoints;
        private String valueProposition;
    }

    @Data
    public static class CreativeStrategy {
        private String bigIdea;
        private String tone;
        private String hookAngle;
        private List<String> contentPillars;
    }

    @Data
    public static class StoryboardShot {
        private int shot;
        private String duration;
        private String scene;
        private String cameraLanguage;
        private String voiceover;
        private String videoPrompt;
    }
}
