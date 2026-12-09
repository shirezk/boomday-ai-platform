package com.marketing.generator.scheduler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.WorkflowRun;
import com.marketing.generator.mapper.WorkflowRunMapper;
import com.marketing.generator.service.SchedulerLockService;
import com.marketing.generator.workflow.WorkflowEngine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 工作流排队恢复调度器：重新提交长时间停留在 queued 的运行。
 * <p>
 * 覆盖两类场景：创建事务提交前异步执行读不到记录、服务重启后内存中的排队任务丢失。
 */
@Slf4j
@Component
public class WorkflowRunRecoveryScheduler {

    private static final String LOCK_NAME = "workflow-run-recovery";
    private static final int QUEUED_STALE_SECONDS = 30;
    private static final int BATCH_SIZE = 20;

    private final WorkflowRunMapper runMapper;
    private final WorkflowEngine engine;
    private final SchedulerLockService schedulerLockService;

    public WorkflowRunRecoveryScheduler(WorkflowRunMapper runMapper,
                                        WorkflowEngine engine,
                                        SchedulerLockService schedulerLockService) {
        this.runMapper = runMapper;
        this.engine = engine;
        this.schedulerLockService = schedulerLockService;
    }

    @Scheduled(fixedDelayString = "${app.workflow.recovery-interval-ms:60000}",
            initialDelayString = "${app.workflow.recovery-initial-delay-ms:20000}")
    public void run() {
        if (!schedulerLockService.tryLock(LOCK_NAME, 50)) {
            return;
        }
        try {
            List<WorkflowRun> queued = runMapper.selectList(new LambdaQueryWrapper<WorkflowRun>()
                    .eq(WorkflowRun::getStatus, "queued")
                    .lt(WorkflowRun::getCreatedAt, LocalDateTime.now().minusSeconds(QUEUED_STALE_SECONDS))
                    .orderByAsc(WorkflowRun::getId)
                    .last("LIMIT " + BATCH_SIZE));
            for (WorkflowRun item : queued) {
                try {
                    log.info("恢复排队中的工作流 runId={}", item.getId());
                    engine.submit(item.getId());
                } catch (Exception e) {
                    log.warn("恢复工作流失败 runId={}: {}", item.getId(), e.getMessage());
                }
            }
        } catch (Exception e) {
            log.error("工作流恢复调度器执行失败: {}", e.getMessage(), e);
        } finally {
            schedulerLockService.unlock(LOCK_NAME);
        }
    }
}
