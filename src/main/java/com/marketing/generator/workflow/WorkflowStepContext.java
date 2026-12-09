package com.marketing.generator.workflow;

import com.marketing.generator.entity.WorkflowRun;
import com.marketing.generator.entity.WorkflowStepRun;
import lombok.Builder;
import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 步骤执行上下文。
 */
@Data
@Builder
public class WorkflowStepContext {

    private WorkflowRun run;
    private WorkflowStepRun step;
    private WorkflowDefinition definition;
    private WorkflowDefinition.StepDef stepDef;
    @Builder.Default
    private Map<String, Object> input = new LinkedHashMap<>();
    @Builder.Default
    private Map<String, Map<String, Object>> stepOutputs = new LinkedHashMap<>();
    private String quality;
    private Long userId;
    private Long taskId;
    private int index;
    private BooleanSupplier cancelled;
    private Consumer<String> progress;

    public boolean isCancelled() {
        return cancelled != null && cancelled.getAsBoolean();
    }

    public void report(String message) {
        if (progress != null) {
            progress.accept(message);
        }
    }

    public String render(String template) {
        return WorkflowTemplateRenderer.render(template, input, stepOutputs, index);
    }

    public Map<String, Object> params() {
        return WorkflowTemplateRenderer.renderParams(stepDef.getParams(), input, stepOutputs, index);
    }

    public String inputString(String key) {
        Object value = input.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    public int inputInt(String key, int fallback) {
        return WorkflowTemplateRenderer.intValue(input.get(key), fallback);
    }

    public boolean inputBool(String key, boolean fallback) {
        return WorkflowTemplateRenderer.boolValue(input.get(key), fallback);
    }

    public Map<String, Object> outputs(String stepKey) {
        Map<String, Object> outputs = stepOutputs.get(stepKey);
        return outputs == null ? Map.of() : outputs;
    }
}
