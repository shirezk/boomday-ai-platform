package com.marketing.generator.workflow;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作流 Agent 的请求与响应对象。
 */
public final class WorkflowDtos {

    private WorkflowDtos() {
    }

    @Data
    public static class QuoteRequest {
        private String workflowCode;
        private Map<String, Object> input = new LinkedHashMap<>();
        private Map<String, Object> options = new LinkedHashMap<>();
    }

    @Data
    public static class CreateRunRequest {
        private String workflowCode;
        private Map<String, Object> input = new LinkedHashMap<>();
        private Map<String, Object> options = new LinkedHashMap<>();
        private String idempotencyKey;
    }

    @Data
    public static class ActionRequest {
        private String action;
        private String stepKey;
        private Long artifactId;
        private Map<String, Object> args = new LinkedHashMap<>();
    }

    @Data
    public static class CatalogItem {
        private String code;
        private String name;
        private String category;
        private String goal;
        private String description;
        private int estimatedSeconds;
        private int estimatedPoints;
        private String badge;
        private List<String> platforms = new ArrayList<>();
        private List<String> outputTypes = new ArrayList<>();
        private List<String> requiredMaterials = new ArrayList<>();
        private List<String> requiredPermissions = new ArrayList<>();
    }

    @Data
    public static class StepQuote {
        private String stepKey;
        private String name;
        private String featureCode;
        private int points;
        private boolean optional;
        private boolean enabled;
        private boolean available = true;
        private boolean permitted = true;
    }

    @Data
    public static class Warning {
        private String code;
        private String stepKey;
        private String message;

        public Warning() {
        }

        public Warning(String code, String stepKey, String message) {
            this.code = code;
            this.stepKey = stepKey;
            this.message = message;
        }
    }

    @Data
    public static class QuoteVO {
        private String workflowCode;
        private int originalPoints;
        private int estimatedPoints;
        private double discount = 1;
        private long expiresAt;
        private int balance;
        private boolean sufficient;
        private int estimatedSeconds;
        private List<StepQuote> breakdown = new ArrayList<>();
        private List<Warning> warnings = new ArrayList<>();
    }

    @Data
    public static class CreateRunVO {
        private Long runId;
        private String runNo;
        private String status;
        private int estimatedPoints;
        private String streamUrl;
    }

    @Data
    public static class StepVO {
        private Long id;
        private String stepKey;
        private String stepType;
        private String name;
        private Integer seq;
        private String status;
        private boolean optional;
        private Integer pointsCost;
        private String errorMsg;
        private LocalDateTime startedAt;
        private LocalDateTime finishedAt;
    }

    @Data
    public static class ArtifactVO {
        private Long id;
        private Long stepId;
        private String type;
        private String title;
        private String content;
        private String url;
        private String coverUrl;
        private String mimeType;
        private Map<String, Object> meta = new LinkedHashMap<>();
        private String status;
        private Integer version;
        private LocalDateTime createdAt;
    }

    @Data
    public static class AdminTemplateVO {
        private Long id;
        private String code;
        private String name;
        private String category;
        private String goal;
        private String description;
        private Integer estimatedSeconds;
        private String status;
        private Integer publishedVersion;
        private String grayJson;
        private Integer sortWeight;
        private boolean builtIn;
        private boolean enabled;
        private long runCount;
        private long successCount;
        private double successRate;
        private String updatedAt;
    }

    @Data
    public static class AdminVersionVO {
        private Long id;
        private Integer version;
        private String status;
        private String remark;
        private String createdAt;
        private String definitionJson;
    }

    @Data
    public static class AdminTemplateDetailVO {
        private AdminTemplateVO template;
        private List<AdminVersionVO> versions = new ArrayList<>();
        private String definitionJson;
    }

    @Data
    public static class CreateTemplateRequest {
        private String code;
        private String name;
        private String category;
        private String goal;
        private String description;
        private Integer estimatedSeconds;
        private String baseCode;
        private String definitionJson;
        private String remark;
    }

    @Data
    public static class SaveTemplateRequest {
        private String name;
        private String category;
        private String goal;
        private String description;
        private Integer estimatedSeconds;
        private String definitionJson;
        private String remark;
    }

    @Data
    public static class GrayRequest {
        private String grayJson;
        private Integer sortWeight;
    }

    @Data
    public static class EnabledRequest {
        private Boolean enabled;
    }

    @Data
    public static class AdminStatsVO {
        private long runCount;
        private long successCount;
        private long failedCount;
        private long runningCount;
        private double successRate;
        private double stepFailureRate;
        private long avgDurationMs;
        private long p95DurationMs;
        private long pointsConsumed;
        private List<Map<String, Object>> stepStats = new ArrayList<>();
    }

    @Data
    public static class RunVO {
        private Long id;
        private String runNo;
        private String workflowCode;
        private String title;
        private String status;
        private String currentStepKey;
        private int estimatedPoints;
        private int actualPoints;
        private long artifactCount;
        private long durationMs;
        private Long publishFlowId;
        private Long coverArtifactId;
        private Long parentTaskId;
        private String errorCode;
        private String errorMsg;
        private LocalDateTime createdAt;
        private LocalDateTime startedAt;
        private LocalDateTime finishedAt;
        private List<StepVO> steps = new ArrayList<>();
        private List<ArtifactVO> artifacts = new ArrayList<>();
    }
}
