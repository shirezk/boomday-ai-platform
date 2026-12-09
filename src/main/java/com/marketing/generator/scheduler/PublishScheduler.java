package com.marketing.generator.scheduler;

import com.marketing.generator.service.PublishService;
import com.marketing.generator.service.SchedulerLockService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时发布调度器：轮询到期的发布流，原子领取后执行。
 * <p>
 * 多实例部署时依赖数据库条件更新保证同一发布流只会被一个实例领取。
 */
@Slf4j
@Component
public class PublishScheduler {

    private static final String LOCK_NAME = "publish-scheduler";

    private final PublishService publishService;
    private final SchedulerLockService schedulerLockService;

    public PublishScheduler(PublishService publishService,
                            SchedulerLockService schedulerLockService) {
        this.publishService = publishService;
        this.schedulerLockService = schedulerLockService;
    }

    @Scheduled(fixedDelayString = "${app.publish.scheduler-interval-ms:30000}",
            initialDelayString = "${app.publish.scheduler-initial-delay-ms:15000}")
    public void run() {
        if (!schedulerLockService.tryLock(LOCK_NAME, 25)) {
            return;
        }
        try {
            int processed = publishService.executeDuePublishes();
            if (processed > 0) {
                log.info("发布调度器本轮处理 {} 条发布流", processed);
            }
        } catch (Exception e) {
            log.error("发布调度器执行失败: {}", e.getMessage(), e);
        } finally {
            schedulerLockService.unlock(LOCK_NAME);
        }
    }
}
