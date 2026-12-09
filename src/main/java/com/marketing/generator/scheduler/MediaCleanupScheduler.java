package com.marketing.generator.scheduler;

import com.marketing.generator.service.MediaAssetService;
import com.marketing.generator.service.SchedulerLockService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 媒体生命周期清理：删除过期且标记为临时/过期的媒体文件。
 */
@Slf4j
@Component
public class MediaCleanupScheduler {

    private static final String LOCK_NAME = "media-cleanup";

    private final MediaAssetService mediaAssetService;
    private final SchedulerLockService schedulerLockService;

    public MediaCleanupScheduler(MediaAssetService mediaAssetService,
                                 SchedulerLockService schedulerLockService) {
        this.mediaAssetService = mediaAssetService;
        this.schedulerLockService = schedulerLockService;
    }

    @Scheduled(fixedDelayString = "${app.file.cleanup-interval-ms:3600000}",
            initialDelayString = "${app.file.cleanup-initial-delay-ms:60000}")
    public void run() {
        if (!schedulerLockService.tryLock(LOCK_NAME, 600)) {
            return;
        }
        try {
            int cleaned = mediaAssetService.cleanupExpired();
            if (cleaned > 0) {
                log.info("媒体清理完成, 删除 {} 个过期文件", cleaned);
            }
        } catch (Exception e) {
            log.error("媒体清理失败: {}", e.getMessage(), e);
        } finally {
            schedulerLockService.unlock(LOCK_NAME);
        }
    }
}
