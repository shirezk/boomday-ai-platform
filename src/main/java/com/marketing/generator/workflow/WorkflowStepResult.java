package com.marketing.generator.workflow;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 步骤执行结果。
 */
@Data
public class WorkflowStepResult {

    private Map<String, Object> outputs = new LinkedHashMap<>();
    private List<WorkflowArtifactDraft> artifacts = new ArrayList<>();
    private String message;

    public static WorkflowStepResult of(Map<String, Object> outputs, List<WorkflowArtifactDraft> artifacts) {
        WorkflowStepResult result = new WorkflowStepResult();
        result.setOutputs(outputs);
        result.setArtifacts(artifacts);
        return result;
    }
}
