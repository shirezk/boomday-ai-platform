package com.marketing.generator.workflow;

/**
 * 工作流步骤处理器 SPI。新增能力只需实现该接口并注册为 Spring Bean。
 */
public interface WorkflowStepHandler {

    String type();

    WorkflowStepResult execute(WorkflowStepContext context) throws Exception;
}
