package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 一站式工作流运行实例。
 */
@Data
@TableName("workflow_run")
public class WorkflowRun {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String runNo;

    private Long userId;

    private String workflowCode;

    private String definitionJson;

    private Integer templateVersion;

    private String title;

    private String inputJson;

    private String status;

    private String currentStepKey;

    private Integer estimatedPoints;

    private Integer actualPoints;

    private Long parentTaskId;

    private Long publishFlowId;

    private Long coverArtifactId;

    private String idempotencyKey;

    private Integer cancelRequested;

    private String errorCode;

    private String errorMsg;

    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
