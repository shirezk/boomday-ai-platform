package com.marketing.generator.scheduler;

import com.marketing.generator.service.DataRetentionService;
import com.marketing.generator.service.SchedulerLockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * B14 数据保留清理调度：默认每天一次，多实例下通过 {@link SchedulerLockService} 保证只执行一次。
 */
@Component
public class DataRetentionScheduler {

    private static final Logger log = LoggerFactory.getLogger(DataRetentionScheduler.class);
    private static final String LOCK_KEY = "data-retention-cleanup";

    private final DataRetentionService dataRetentionService;
    private final SchedulerLockService schedulerLockService;

    public DataRetentionScheduler(DataRetentionService dataRetentionService,
                                  SchedulerLockService schedulerLockService) {
        this.dataRetentionService = dataRetentionService;
        this.schedulerLockService = schedulerLockService;
    }

    @Scheduled(fixedDelayString = "${app.retention.interval-ms:86400000}",
            initialDelayString = "${app.retention.initial-delay-ms:300000}")
    public void run() {
        if (!schedulerLockService.tryLock(LOCK_KEY, 600)) {
            return;
        }
        try {
            long deleted = dataRetentionService.run();
            if (deleted > 0) {
                log.info("[数据保留清理] 调度完成，共删除 {} 条", deleted);
            }
        } catch (Exception e) {
            log.error("[数据保留清理] 调度失败: {}", e.getMessage(), e);
        } finally {
            schedulerLockService.unlock(LOCK_KEY);
        }
    }
}
