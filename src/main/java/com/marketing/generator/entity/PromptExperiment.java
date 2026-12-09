package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("prompt_experiment")
public class PromptExperiment {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String promptCode;

    private String name;

    /** draft/running/stopped */
    private String status;

    private String description;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
