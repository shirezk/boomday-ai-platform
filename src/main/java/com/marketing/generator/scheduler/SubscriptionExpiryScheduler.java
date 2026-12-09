package com.marketing.generator.scheduler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.Subscription;
import com.marketing.generator.entity.Workspace;
import com.marketing.generator.mapper.SubscriptionMapper;
import com.marketing.generator.mapper.WorkspaceMapper;
import com.marketing.generator.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 订阅到期提醒：每天扫描即将到期的工作空间订阅，提前通知空间所有者。
 * 同一个订阅在同一天只提醒一次，避免重复打扰。
 */
@Slf4j
@Component
public class SubscriptionExpiryScheduler {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String KEY_PREFIX = "subscription:expiry:notified:";

    private final SubscriptionMapper subscriptionMapper;
    private final WorkspaceMapper workspaceMapper;
    private final NotificationService notificationService;
    private final StringRedisTemplate stringRedisTemplate;

    @Value("${app.subscription.expiry-notify-days:3}")
    private int notifyDays;

    public SubscriptionExpiryScheduler(SubscriptionMapper subscriptionMapper,
                                       WorkspaceMapper workspaceMapper,
                                       NotificationService notificationService,
                                       StringRedisTemplate stringRedisTemplate) {
        this.subscriptionMapper = subscriptionMapper;
        this.workspaceMapper = workspaceMapper;
        this.notificationService = notificationService;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Scheduled(cron = "${app.subscription.expiry-cron:0 0 9 * * *}")
    public void notifyExpiringSubscriptions() {
        LocalDateTime now = LocalDateTime.now();
        int days = notifyDays <= 0 ? 3 : Math.min(notifyDays, 30);
        List<Subscription> subscriptions;
        try {
            subscriptions = subscriptionMapper.selectList(new LambdaQueryWrapper<Subscription>()
                    .eq(Subscription::getStatus, "active")
                    .isNotNull(Subscription::getCurrentPeriodEnd)
                    .ge(Subscription::getCurrentPeriodEnd, now)
                    .le(Subscription::getCurrentPeriodEnd, now.plusDays(days)));
        } catch (Exception e) {
            log.warn("订阅到期扫描失败: {}", e.getMessage());
            return;
        }
        if (subscriptions == null || subscriptions.isEmpty()) {
            return;
        }
        int sent = 0;
        for (Subscription subscription : subscriptions) {
            if (notifyOne(subscription)) {
                sent++;
            }
        }
        if (sent > 0) {
            log.info("订阅到期提醒完成，发送 {} 条", sent);
        }
    }

    private boolean notifyOne(Subscription subscription) {
        try {
            Workspace workspace = subscription.getWorkspaceId() == null
                    ? null : workspaceMapper.selectById(subscription.getWorkspaceId());
            if (workspace == null || workspace.getOwnerUserId() == null) {
                return false;
            }
            if (!markNotified(subscription)) {
                return false;
            }
            String name = workspace.getName() == null ? "当前工作空间" : workspace.getName();
            String end = subscription.getCurrentPeriodEnd() == null
                    ? "-" : DATE_TIME.format(subscription.getCurrentPeriodEnd());
            notificationService.notifyWithBiz(workspace.getOwnerUserId(), "subscription", "订阅即将到期",
                    "工作空间「" + name + "」的订阅将于 " + end + " 到期，请及时续费以免影响席位与用量额度。",
                    "subscription", subscription.getId(), true);
            return true;
        } catch (Exception e) {
            log.warn("订阅到期提醒失败 subscriptionId={}: {}", subscription.getId(), e.getMessage());
            return false;
        }
    }

    /**
     * Redis 去重：写入成功才发送；Redis 不可用时退化为允许发送，避免漏提醒。
     */
    private boolean markNotified(Subscription subscription) {
        String key = KEY_PREFIX + subscription.getId() + ":" + LocalDateTime.now().toLocalDate();
        try {
            Boolean first = stringRedisTemplate.opsForValue()
                    .setIfAbsent(key, "1", Duration.ofDays(2));
            return Boolean.TRUE.equals(first);
        } catch (Exception e) {
            return true;
        }
    }
}
