package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("queue_job_log")
@Schema(description = "队列任务日志")
public class QueueJobLog {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键")
    private Long id;

    @Schema(description = "队列名称")
    private String queueName;

    @Schema(description = "任务ID")
    private String jobId;

    @Schema(description = "任务载荷JSON")
    private String payload;

    @Schema(description = "状态: pending/running/success/failed")
    private String status;

    @Schema(description = "开始时间")
    private LocalDateTime startedAt;

    @Schema(description = "完成时间")
    private LocalDateTime finishedAt;

    @Schema(description = "执行时长(毫秒)")
    private Long durationMs;

    @Schema(description = "错误信息")
    private String error;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;
}
