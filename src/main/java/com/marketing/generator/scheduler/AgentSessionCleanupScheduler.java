package com.marketing.generator.scheduler;

import com.marketing.generator.service.AgentSessionService;
import com.marketing.generator.service.SchedulerLockService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Agent SSE 会话清理调度（B2）：
 * 把长时间无心跳的 active 会话标为 expired，供重启恢复与多实例观测使用。
 * 复用 {@link SchedulerLockService} 保证多实例下互斥执行。
 */
@Slf4j
@Component
public class AgentSessionCleanupScheduler {

    private static final String LOCK_NAME = "agent-session-cleanup";
    private static final Duration IDLE_TIMEOUT = Duration.ofHours(2);

    private final AgentSessionService agentSessionService;
    private final SchedulerLockService schedulerLockService;

    public AgentSessionCleanupScheduler(AgentSessionService agentSessionService,
                                        SchedulerLockService schedulerLockService) {
        this.agentSessionService = agentSessionService;
        this.schedulerLockService = schedulerLockService;
    }

    @Scheduled(fixedDelayString = "${app.agent.session-cleanup-interval-ms:3600000}",
            initialDelayString = "${app.agent.session-cleanup-initial-delay-ms:120000}")
    public void run() {
        if (!schedulerLockService.tryLock(LOCK_NAME, 600)) {
            return;
        }
        try {
            int expired = agentSessionService.expireStale(IDLE_TIMEOUT);
            if (expired > 0) {
                log.info("Agent SSE 会话清理完成, 过期 {} 个", expired);
            }
        } catch (Exception e) {
            log.error("Agent SSE 会话清理失败: {}", e.getMessage(), e);
        } finally {
            schedulerLockService.unlock(LOCK_NAME);
        }
    }
}
