package com.marketing.generator.scheduler;

import com.marketing.generator.service.HealthCheckService;
import com.marketing.generator.service.SchedulerLockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 模型健康检查调度器
 * 每 5 分钟遍历所有已启用的 LLM 模型发送探活请求,
 * 更新 last_health_time 与 last_health_status 字段, 连续失败时自动切换到 fallback_model_id
 */
@Component
public class ModelHealthScheduler {

    private static final Logger log = LoggerFactory.getLogger(ModelHealthScheduler.class);

    private static final String LOCK_NAME = "model-health";

    private final HealthCheckService healthCheckService;
    private final SchedulerLockService schedulerLockService;

    public ModelHealthScheduler(HealthCheckService healthCheckService,
                                SchedulerLockService schedulerLockService) {
        this.healthCheckService = healthCheckService;
        this.schedulerLockService = schedulerLockService;
    }

    /**
     * 定时执行模型健康检查(遍历所有已启用模型)
     * 默认 30 分钟一次，可通过 app.model-health.interval-ms 调整
     */
    @Scheduled(fixedRateString = "${app.model-health.interval-ms:1800000}",
            initialDelayString = "${app.model-health.initial-delay-ms:60000}")
    public void checkModelHealth() {
        if (!schedulerLockService.tryLock(LOCK_NAME, 250)) {
            return;
        }
        try {
            healthCheckService.checkAllModels();
        } catch (Exception e) {
            log.error("定时模型健康检查异常", e);
        } finally {
            schedulerLockService.unlock(LOCK_NAME);
        }
    }
}
