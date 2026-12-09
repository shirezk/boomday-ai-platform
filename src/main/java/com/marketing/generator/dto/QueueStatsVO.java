package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "队列统计")
public class QueueStatsVO {

    @Schema(description = "总任务数")
    private long totalJobs;

    @Schema(description = "待处理任务数")
    private long pendingCount;

    @Schema(description = "运行中任务数")
    private long runningCount;

    @Schema(description = "成功任务数")
    private long successCount;

    @Schema(description = "失败任务数")
    private long failedCount;

    @Schema(description = "平均执行时长(毫秒)")
    private long avgDurationMs;

    @Schema(description = "失败率")
    private double failureRate;

    @Schema(description = "各队列统计明细")
    private List<QueueStatItem> queueBreakdown;

    @Data
    @Schema(description = "单个队列统计")
    public static class QueueStatItem {

        @Schema(description = "队列名称")
        private String queueName;

        @Schema(description = "总任务数")
        private long total;

        @Schema(description = "待处理任务数")
        private long pending;

        @Schema(description = "运行中任务数")
        private long running;

        @Schema(description = "成功任务数")
        private long success;

        @Schema(description = "失败任务数")
        private long failed;

        @Schema(description = "平均执行时长(毫秒)")
        private long avgDurationMs;
    }
}
