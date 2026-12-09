package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工作流产物。
 */
@Data
@TableName("workflow_artifact")
public class WorkflowArtifact {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long runId;

    private Long stepId;

    private String artifactType;

    private String title;

    private String content;

    private String url;

    private String coverUrl;

    private String mimeType;

    private String metaJson;

    private String status;

    private Integer version;

    private LocalDateTime createdAt;
}
