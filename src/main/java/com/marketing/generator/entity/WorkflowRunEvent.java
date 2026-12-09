package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流运行事件，用于 SSE 回放。
 */
@Data
@TableName("workflow_run_event")
public class WorkflowRunEvent {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long runId;

    private Integer seq;

    private String eventType;

    private String payloadJson;

    private LocalDateTime createdAt;
}
