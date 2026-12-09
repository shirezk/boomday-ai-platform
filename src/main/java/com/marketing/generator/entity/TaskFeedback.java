package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 任务结果反馈：有用/无用/有错误，以及错误归因。
 */
@Data
@TableName("task_feedback")
@Schema(description = "任务结果反馈")
public class TaskFeedback {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long taskId;

    @Schema(description = "useful/useless/error")
    private String rating;

    @Schema(description = "错误类型: fact/compliance/format/duplicate/other")
    private String reason;

    private String detail;

    private String model;

    private String promptVersion;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
