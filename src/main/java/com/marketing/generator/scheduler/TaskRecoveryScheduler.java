package com.marketing.generator.scheduler;

import com.marketing.generator.service.SchedulerLockService;
import com.marketing.generator.service.TaskQueueService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 任务恢复调度器：恢复租约过期的 RUNNING 任务，并派发到期的重试任务。
 */
@Slf4j
@Component
public class TaskRecoveryScheduler {

    private static final String LOCK_NAME = "task-recovery";

    private final TaskQueueService taskQueueService;
    private final SchedulerLockService schedulerLockService;

    public TaskRecoveryScheduler(TaskQueueService taskQueueService,
                                 SchedulerLockService schedulerLockService) {
        this.taskQueueService = taskQueueService;
        this.schedulerLockService = schedulerLockService;
    }

    @Scheduled(fixedDelayString = "${app.task.recovery-interval-ms:60000}",
            initialDelayString = "${app.task.recovery-initial-delay-ms:30000}")
    public void run() {
        if (!schedulerLockService.tryLock(LOCK_NAME, 50)) {
            return;
        }
        try {
            int processed = taskQueueService.recoverAndDispatch();
            if (processed > 0) {
                log.info("任务恢复调度器本轮处理 {} 个任务", processed);
            }
        } catch (Exception e) {
            log.error("任务恢复调度器执行失败: {}", e.getMessage(), e);
        } finally {
            schedulerLockService.unlock(LOCK_NAME);
        }
    }
}
