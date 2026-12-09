package com.marketing.generator.workflow;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作流模板定义。MVP 使用代码内置模板，后续可平滑迁移到数据库配置。
 */
@Data
public class WorkflowDefinition {

    private String code;
    private String name;
    private String category;
    private String goal;
    private String description;
    private int estimatedSeconds;
    private List<String> requiredPermissions = new ArrayList<>();
    private List<FieldDef> inputSchema = new ArrayList<>();
    private List<StepDef> steps = new ArrayList<>();
    private Map<String, Map<String, Object>> qualityProfiles = new LinkedHashMap<>();

    @Data
    public static class FieldDef {
        private String key;
        private String label;
        private String type;
        private boolean required;
        private Object defaultValue;
        private Integer maxLength;
        private List<String> options = new ArrayList<>();
        private Integer maxCount;
        private String placeholder;
    }

    @Data
    public static class StepDef {
        private String key;
        private String type;
        private String name;
        private List<String> dependsOn = new ArrayList<>();
        private boolean optional;
        private boolean defaultEnabled = true;
        private boolean checkpoint;
        private String featureCode;
        private Map<String, Object> params = new LinkedHashMap<>();
        private int timeoutSeconds = 300;
        private int maxAttempts = 2;
        private List<OutputDef> outputs = new ArrayList<>();
    }

    @Data
    public static class OutputDef {
        private String key;
        private String type;
        private String title;
        private boolean multiple;
    }
}
