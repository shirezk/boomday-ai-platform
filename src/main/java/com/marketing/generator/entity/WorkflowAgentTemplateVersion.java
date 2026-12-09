package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 一站式工作流模板版本：每次发布形成不可变版本，支持回滚。
 */
@Data
@TableName("workflow_agent_template_version")
public class WorkflowAgentTemplateVersion {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long templateId;

    private Integer version;

    private String definitionJson;

    private String status;

    private String remark;

    private Long createdBy;

    private LocalDateTime createdAt;
}
