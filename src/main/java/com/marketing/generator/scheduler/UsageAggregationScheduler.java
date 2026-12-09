package com.marketing.generator.scheduler;

import com.marketing.generator.service.BillingService;
import com.marketing.generator.service.SchedulerLockService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 每日用量聚合与预算检查；多实例通过数据库调度锁互斥。
 */
@Slf4j
@Component
public class UsageAggregationScheduler {

    private static final String LOCK_NAME = "usage-aggregate";

    private final BillingService billingService;
    private final SchedulerLockService schedulerLockService;

    public UsageAggregationScheduler(BillingService billingService,
                                     SchedulerLockService schedulerLockService) {
        this.billingService = billingService;
        this.schedulerLockService = schedulerLockService;
    }

    @Scheduled(cron = "${app.billing.aggregate-cron:0 30 1 * * ?}")
    public void run() {
        if (!schedulerLockService.tryLock(LOCK_NAME, 3600)) {
            return;
        }
        try {
            billingService.aggregate(LocalDate.now().minusDays(1));
            billingService.checkBudgets();
        } catch (Exception e) {
            log.error("用量聚合/预算检查失败: {}", e.getMessage(), e);
        } finally {
            schedulerLockService.unlock(LOCK_NAME);
        }
    }
}
