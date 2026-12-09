package com.marketing.generator.workflow;

/**
 * 工作流步骤异常，携带错误码与是否可重试。
 */
public class WorkflowStepException extends RuntimeException {

    private final String code;
    private final boolean retryable;

    public WorkflowStepException(String code, String message, boolean retryable) {
        super(message);
        this.code = code;
        this.retryable = retryable;
    }

    public WorkflowStepException(String message, boolean retryable) {
        this("STEP_FAILED", message, retryable);
    }

    public String getCode() {
        return code;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
