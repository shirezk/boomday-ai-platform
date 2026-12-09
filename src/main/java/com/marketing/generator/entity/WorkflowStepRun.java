package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流步骤运行记录。
 */
@Data
@TableName("workflow_step_run")
public class WorkflowStepRun {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long runId;

    private String stepKey;

    private String stepType;

    private String name;

    private Integer seq;

    private String status;

    private Integer optional;

    private String dependsOn;

    private String outputJson;

    private Long taskId;

    private Integer attempts;

    private Integer pointsCost;

    private String errorCode;

    private String errorMsg;

    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;
}
