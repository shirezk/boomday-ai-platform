package com.marketing.generator.scheduler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.engine.DouyinVideoService;
import com.marketing.generator.engine.VideoQueryResult;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.GenTaskResult;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.GenTaskResultMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.config.StorageProperties;
import com.marketing.generator.service.MailService;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.SchedulerLockService;
import com.marketing.generator.service.TaskRefundService;
import com.marketing.generator.service.VideoStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class VideoStatusScheduler {

    private static final Logger log = LoggerFactory.getLogger(VideoStatusScheduler.class);

    private static final long TIMEOUT_HOURS = 24;
    private static final String LOCK_NAME = "video-status";
    private static final String OWNER = "video-" + java.util.UUID.randomUUID().toString().substring(0, 8);

    private final GenTaskMapper genTaskMapper;
    private final GenTaskResultMapper genTaskResultMapper;
    private final SysUserMapper sysUserMapper;
    private final DouyinVideoService douyinVideoService;
    private final MailService mailService;
    private final NotificationService notificationService;
    private final VideoStorageService videoStorageService;
    private final StorageProperties storageProperties;
    private final SchedulerLockService schedulerLockService;
    private final TaskRefundService taskRefundService;

    public VideoStatusScheduler(GenTaskMapper genTaskMapper,
                                GenTaskResultMapper genTaskResultMapper,
                                SysUserMapper sysUserMapper,
                                DouyinVideoService douyinVideoService,
                                MailService mailService,
                                NotificationService notificationService,
                                VideoStorageService videoStorageService,
                                StorageProperties storageProperties,
                                SchedulerLockService schedulerLockService,
                                TaskRefundService taskRefundService) {
        this.genTaskMapper = genTaskMapper;
        this.genTaskResultMapper = genTaskResultMapper;
        this.sysUserMapper = sysUserMapper;
        this.douyinVideoService = douyinVideoService;
        this.mailService = mailService;
        this.notificationService = notificationService;
        this.videoStorageService = videoStorageService;
        this.storageProperties = storageProperties;
        this.schedulerLockService = schedulerLockService;
        this.taskRefundService = taskRefundService;
    }

    @Scheduled(fixedRate = 120000)
    public void checkVideoTasks() {
        if (!schedulerLockService.tryLock(LOCK_NAME, 100)) {
            return;
        }
        try {
            List<GenTask> tasks = genTaskMapper.selectList(new LambdaQueryWrapper<GenTask>()
                    .eq(GenTask::getStatus, "RUNNING")
                    .isNotNull(GenTask::getThirdPartyTaskId));
            if (tasks.isEmpty()) {
                return;
            }
            log.info("定时检查视频任务, 共{}个", tasks.size());
            for (GenTask task : tasks) {
                try {
                    if (genTaskMapper.claimRunning(task.getId(), OWNER) == 0) {
                        continue;
                    }
                    processTask(task);
                } catch (Exception e) {
                    log.error("处理视频任务异常, taskId={}", task.getId(), e);
                }
            }
        } finally {
            schedulerLockService.unlock(LOCK_NAME);
        }
    }

    /**
     * 手动刷新单个视频任务状态，复用定时任务的成功/失败处理逻辑（含邮件通知）。
     * 返回处理后的任务最新状态：SUCCESS / FAILED / RUNNING（仍在生成中）。
     */
    public String refreshTask(GenTask task) {
        if (genTaskMapper.claimRunning(task.getId(), OWNER) == 0) {
            GenTask latest = genTaskMapper.selectById(task.getId());
            return latest != null ? latest.getStatus() : task.getStatus();
        }
        processTask(task);
        GenTask latest = genTaskMapper.selectById(task.getId());
        return latest != null ? latest.getStatus() : task.getStatus();
    }

    private void processTask(GenTask task) {
        // 用户已请求取消：不再轮询第三方，直接置为已取消
        if (Integer.valueOf(1).equals(task.getCancelRequested())) {
            markCancelled(task);
            return;
        }
        if (isTimeout(task)) {
            markFailed(task, "视频生成超时");
            return;
        }

        VideoQueryResult result = douyinVideoService.queryVideoStatusOnce(task);
        if (result.isSuccess()) {
            markSuccess(task, result);
        } else if (result.isFailed()) {
            markFailed(task, result.getErrorMsg());
        }
    }

    private boolean isTimeout(GenTask task) {
        if (task.getCreateTime() == null) {
            return false;
        }
        return Duration.between(task.getCreateTime(), LocalDateTime.now()).toHours() >= TIMEOUT_HOURS;
    }

    private void markSuccess(GenTask task, VideoQueryResult result) {
        String localVideoUrl = videoStorageService.downloadVideo(task.getId(), result.getVideoUrl());
        String localCoverUrl = videoStorageService.downloadCover(task.getId(), result.getCoverUrl());

        GenTaskResult existing = genTaskResultMapper.selectOne(
                new LambdaQueryWrapper<GenTaskResult>().eq(GenTaskResult::getTaskId, task.getId()));
        if (existing != null) {
            existing.setVideoUrl(localVideoUrl);
            existing.setCoverUrl(localCoverUrl);
            genTaskResultMapper.updateById(existing);
        } else {
            GenTaskResult newResult = new GenTaskResult();
            newResult.setTaskId(task.getId());
            newResult.setResultType("video");
            newResult.setVideoUrl(localVideoUrl);
            newResult.setCoverUrl(localCoverUrl);
            genTaskResultMapper.insert(newResult);
        }

        long durationMs = task.getCreateTime() != null
                ? Duration.between(task.getCreateTime(), LocalDateTime.now()).toMillis() : 0L;
        if (genTaskMapper.completeRunning(task.getId(), durationMs) == 0) {
            // 已被其它实例处理，避免重复通知
            log.info("视频任务状态已变更，跳过重复通知, taskId={}", task.getId());
            return;
        }

        sendNotification(task, toAbsoluteUrl(localVideoUrl));
        log.info("视频任务完成, taskId={}, videoUrl={}", task.getId(), localVideoUrl);
    }

    private void markCancelled(GenTask task) {
        long durationMs = task.getCreateTime() != null
                ? Duration.between(task.getCreateTime(), LocalDateTime.now()).toMillis() : 0L;
        int updated = genTaskMapper.finishCancelled(task.getId(), durationMs);
        if (updated > 0) {
            refund(task, "视频任务已取消");
            log.info("视频任务已取消, taskId={}", task.getId());
        }
    }

    private void markFailed(GenTask task, String errorMsg) {
        long durationMs = task.getCreateTime() != null
                ? Duration.between(task.getCreateTime(), LocalDateTime.now()).toMillis() : 0L;
        genTaskMapper.failRunning(task.getId(), errorMsg, durationMs);
        log.warn("视频任务失败, taskId={}, error={}", task.getId(), errorMsg);
        refund(task, "视频生成失败");
        // A5 写入站内失败通知（best-effort，不影响任务状态流转）
        if (task.getUserId() != null) {
            try {
                notificationService.notifyWithBiz(task.getUserId(), "generate", "视频生成失败",
                        String.format("品牌：%s，平台：%s，失败原因：%s",
                                task.getBrand(), task.getPlatform(), errorMsg),
                        "task", task.getId(), false);
            } catch (Exception e) {
                log.warn("写入视频失败站内通知异常(已忽略), taskId={}", task.getId(), e);
            }
        }
    }

    /**
     * 视频终态退款：按任务汇总消费流水退回，避免取消或失败后积分损失。
     */
    private void refund(GenTask task, String reason) {
        if (task == null) {
            return;
        }
        try {
            taskRefundService.refundTask(task.getId(), task.getUserId(), reason);
        } catch (Exception e) {
            log.warn("视频任务退款异常 taskId={}: {}", task.getId(), e.getMessage());
        }
    }

    private String toAbsoluteUrl(String url) {
        if (url == null || url.isBlank()) {
            return url;
        }
        if (url.startsWith("http://") || url.startsWith("https://")) {
            return url;
        }
        String base = storageProperties.getPublicBaseUrl();
        if (base == null || base.isBlank()) {
            return url;
        }
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return url.startsWith("/") ? base + url : base + "/" + url;
    }

    private void sendNotification(GenTask task, String videoUrl) {
        if (task.getUserId() == null) {
            return;
        }
        SysUser user = sysUserMapper.selectById(task.getUserId());
        if (user == null) {
            return;
        }
        mailService.sendVideoSuccessNotification(user.getEmail(), task.getBrand(), task.getPlatform(), videoUrl);
        // A5 写入站内成功通知（sendEmail=false，避免与上方专用视频邮件重复发送）
        try {
            notificationService.notifyWithBiz(task.getUserId(), "generate", "视频生成成功",
                    String.format("品牌：%s，平台：%s，视频已生成完成，请在任务历史中查看。",
                            task.getBrand(), task.getPlatform()),
                    "task", task.getId(), false);
        } catch (Exception e) {
            log.warn("写入视频成功站内通知异常(已忽略), taskId={}", task.getId(), e);
        }
    }
}
