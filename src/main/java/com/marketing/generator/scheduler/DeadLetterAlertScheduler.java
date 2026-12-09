package com.marketing.generator.scheduler;

import com.marketing.generator.service.AlertDeliveryService;
import com.marketing.generator.service.QueueMonitorService;
import com.marketing.generator.service.SchedulerLockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * B3 失败隔离告警：定期扫描死信任务数，超过阈值时打出 ERROR 日志（供日志/告警平台消费）。
 * B11 起同时通过 {@link AlertDeliveryService} 落库并投递邮件/Webhook，带冷却时间避免重复轰炸。
 * 复用 {@link SchedulerLockService} 保证多实例下只执行一次。
 */
@Component
public class DeadLetterAlertScheduler {

    private static final Logger log = LoggerFactory.getLogger(DeadLetterAlertScheduler.class);
    private static final String LOCK_KEY = "dead-letter-alert";

    private final QueueMonitorService queueMonitorService;
    private final SchedulerLockService schedulerLockService;
    private final AlertDeliveryService alertDeliveryService;

    @Value("${app.aitoearn.dead-letter.alert-threshold:5}")
    private int threshold;

    @Value("${app.aitoearn.dead-letter.delivery-cooldown-minutes:30}")
    private int deliveryCooldownMinutes;

    private Instant lastDeliveredAt = Instant.EPOCH;

    public DeadLetterAlertScheduler(QueueMonitorService queueMonitorService,
                                    SchedulerLockService schedulerLockService,
                                    AlertDeliveryService alertDeliveryService) {
        this.queueMonitorService = queueMonitorService;
        this.schedulerLockService = schedulerLockService;
        this.alertDeliveryService = alertDeliveryService;
    }

    @Scheduled(fixedDelayString = "${app.aitoearn.dead-letter.alert-interval-ms:300000}",
            initialDelayString = "${app.aitoearn.dead-letter.alert-initial-delay-ms:60000}")
    public void alertIfExceeded() {
        if (!schedulerLockService.tryLock(LOCK_KEY, 60)) {
            return;
        }
        try {
            checkAndAlert();
        } finally {
            schedulerLockService.unlock(LOCK_KEY);
        }
    }

    /**
     * 扫描并按阈值告警，返回当前死信数（便于单测断言）。
     */
    public long checkAndAlert() {
        long count = queueMonitorService.deadLetterCount();
        if (count >= threshold) {
            log.error("[死信告警] 失败隔离任务数 {} 已达阈值 {}，请尽快在管理端队列监控排查并重试", count, threshold);
            deliverIfCooledDown(count);
        } else if (count > 0) {
            log.info("[死信监控] 当前死信任务数 {}，阈值 {}", count, threshold);
        }
        return count;
    }

    private void deliverIfCooledDown(long count) {
        Instant now = Instant.now();
        Duration cooldown = Duration.ofMinutes(Math.max(deliveryCooldownMinutes, 0));
        if (!lastDeliveredAt.equals(Instant.EPOCH) && now.isBefore(lastDeliveredAt.plus(cooldown))) {
            return;
        }
        lastDeliveredAt = now;
        try {
            alertDeliveryService.deliver("queue_backlog", "critical", "生成任务死信达到阈值",
                    "当前死信任务数 " + count + "，阈值 " + threshold + "，请尽快在管理端队列监控排查并重试。");
        } catch (Exception e) {
            log.error("[死信告警] 投递失败: {}", e.getMessage(), e);
        }
    }
}
