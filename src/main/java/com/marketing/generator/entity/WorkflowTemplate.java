package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户工作流模板：从历史任务保存的可复用生成参数。
 */
@Data
@TableName("workflow_template")
@Schema(description = "用户工作流模板")
public class WorkflowTemplate {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long workspaceId;

    private String name;

    private String description;

    private String module;

    private String taskType;

    private String platform;

    private Long brandId;

    @Schema(description = "来源任务ID")
    private Long sourceTaskId;

    @Schema(description = "生成请求参数快照JSON")
    private String paramsJson;

    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
