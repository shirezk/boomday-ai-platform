package com.marketing.generator.scheduler;

import com.marketing.generator.service.ContentMetricSyncService;
import com.marketing.generator.service.SchedulerLockService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * A2 平台指标自动回收定时任务。
 * <p>
 * 默认开启（app.aitoearn.metrics-sync.enabled 缺省为 true），可通过配置显式关闭。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.aitoearn.metrics-sync", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class ContentMetricSyncScheduler {

    private static final String LOCK_KEY = "content_metric_sync";

    @Autowired
    private ContentMetricSyncService contentMetricSyncService;
    @Autowired
    private SchedulerLockService schedulerLockService;
    @Value("${app.aitoearn.metrics-sync.lock-seconds:120}")
    private int lockSeconds;

    @Scheduled(cron = "${app.aitoearn.metrics-sync.cron:0 10 2 * * ?}")
    public void sync() {
        if (!schedulerLockService.tryLock(LOCK_KEY, lockSeconds)) {
            log.debug("A2 指标同步未获取到锁，跳过本轮");
            return;
        }
        try {
            int n = contentMetricSyncService.syncOnce();
            log.info("A2 指标定时同步完成，写入 {} 条", n);
        } catch (Exception e) {
            log.error("A2 指标定时同步异常: {}", e.getMessage(), e);
        } finally {
            schedulerLockService.unlock(LOCK_KEY);
        }
    }
}
