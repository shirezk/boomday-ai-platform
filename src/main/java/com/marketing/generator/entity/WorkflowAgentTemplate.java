package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 一站式工作流模板治理记录：一条记录对应一个模板编码，具体定义存放在版本表。
 */
@Data
@TableName("workflow_agent_template")
public class WorkflowAgentTemplate {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;

    private String name;

    private String category;

    private String goal;

    private String description;

    private Integer estimatedSeconds;

    private String status;

    private Integer publishedVersion;

    private String grayJson;

    private Integer sortWeight;

    private Integer builtIn;

    private Integer enabled;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
