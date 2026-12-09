package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.QueueStatsVO;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.QueueJobLog;
import com.marketing.generator.service.QueueMonitorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "队列监控")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/queue")
public class AdminQueueMonitorController {

    private final QueueMonitorService queueMonitorService;

    public AdminQueueMonitorController(QueueMonitorService queueMonitorService) {
        this.queueMonitorService = queueMonitorService;
    }

    @Operation(summary = "队列统计", description = "返回各状态任务数、平均执行时长、失败率及各队列明细")
    @GetMapping("/stats")
    public Result<QueueStatsVO> stats() {
        return Result.success(queueMonitorService.getStats());
    }

    @Operation(summary = "任务列表分页", description = "支持按队列名称、状态筛选")
    @GetMapping("/jobs")
    public Result<Page<QueueJobLog>> jobs(
            @Parameter(description = "队列名称") @RequestParam(required = false) String queueName,
            @Parameter(description = "状态") @RequestParam(required = false) String status,
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页大小") @RequestParam(defaultValue = "10") int size) {
        return Result.success(queueMonitorService.listJobs(queueName, status, page, size));
    }

    @Operation(summary = "重试失败任务", description = "重置状态为 pending 并重新入队")
    @PostMapping("/retry/{id}")
    public Result<Void> retry(@Parameter(description = "队列任务日志ID") @PathVariable Long id) {
        queueMonitorService.retry(id);
        return Result.success();
    }

    @Operation(summary = "队列名称列表", description = "返回已知的队列名称")
    @GetMapping("/queue-names")
    public Result<List<String>> queueNames() {
        return Result.success(queueMonitorService.listQueueNames());
    }

    @Operation(summary = "死信任务列表", description = "B3：达到最大重试次数后仍失败的任务（失败隔离视图），可复用 /retry 重试")
    @GetMapping("/dead-letters")
    public Result<Page<GenTask>> deadLetters(
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页大小") @RequestParam(defaultValue = "20") int size) {
        return Result.success(queueMonitorService.listDeadLetters(page, size));
    }

    @Operation(summary = "死信任务数量", description = "B3：用于失败告警阈值判断")
    @GetMapping("/dead-letters/count")
    public Result<Long> deadLetterCount() {
        return Result.success(queueMonitorService.deadLetterCount());
    }

    @Operation(summary = "批量重试死信任务", description = "对选中的死信任务重新入队，返回成功与失败数量")
    @PostMapping("/dead-letters/retry")
    public Result<java.util.Map<String, Object>> retryDeadLetters(@RequestBody List<Long> ids) {
        return Result.success(queueMonitorService.batchRetryDeadLetters(ids));
    }

    @Operation(summary = "批量丢弃死信任务", description = "将选中的死信任务置为已取消，从失败隔离视图移除")
    @PostMapping("/dead-letters/discard")
    public Result<java.util.Map<String, Object>> discardDeadLetters(@RequestBody List<Long> ids) {
        return Result.success(queueMonitorService.batchDiscardDeadLetters(ids));
    }
}
