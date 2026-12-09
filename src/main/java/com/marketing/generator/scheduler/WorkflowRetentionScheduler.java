package com.marketing.generator.scheduler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.WorkflowArtifact;
import com.marketing.generator.entity.WorkflowRun;
import com.marketing.generator.entity.WorkflowRunEvent;
import com.marketing.generator.entity.WorkflowStepRun;
import com.marketing.generator.mapper.WorkflowArtifactMapper;
import com.marketing.generator.mapper.WorkflowRunEventMapper;
import com.marketing.generator.mapper.WorkflowRunMapper;
import com.marketing.generator.mapper.WorkflowStepRunMapper;
import com.marketing.generator.service.SchedulerLockService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 工作流数据保留：事件保留 7 天，运行记录保留 180 天；任务与积分流水不受影响。
 */
@Slf4j
@Component
public class WorkflowRetentionScheduler {

    private static final String LOCK_KEY = "workflow-retention-cleanup";
    private static final int BATCH_SIZE = 200;

    private final WorkflowRunMapper runMapper;
    private final WorkflowStepRunMapper stepMapper;
    private final WorkflowArtifactMapper artifactMapper;
    private final WorkflowRunEventMapper eventMapper;
    private final SchedulerLockService schedulerLockService;

    @Value("${app.workflow.event-retention-days:7}")
    private int eventRetentionDays;

    @Value("${app.workflow.run-retention-days:180}")
    private int runRetentionDays;

    public WorkflowRetentionScheduler(WorkflowRunMapper runMapper,
                                      WorkflowStepRunMapper stepMapper,
                                      WorkflowArtifactMapper artifactMapper,
                                      WorkflowRunEventMapper eventMapper,
                                      SchedulerLockService schedulerLockService) {
        this.runMapper = runMapper;
        this.stepMapper = stepMapper;
        this.artifactMapper = artifactMapper;
        this.eventMapper = eventMapper;
        this.schedulerLockService = schedulerLockService;
    }

    @Scheduled(fixedDelayString = "${app.workflow.retention-interval-ms:86400000}",
            initialDelayString = "${app.workflow.retention-initial-delay-ms:600000}")
    public void run() {
        if (!schedulerLockService.tryLock(LOCK_KEY, 600)) {
            return;
        }
        try {
            int events = cleanupEvents();
            int runs = cleanupRuns();
            if (events > 0 || runs > 0) {
                log.info("[工作流保留清理] 删除事件 {} 条，运行 {} 条", events, runs);
            }
        } catch (Exception e) {
            log.error("[工作流保留清理] 调度失败: {}", e.getMessage(), e);
        } finally {
            schedulerLockService.unlock(LOCK_KEY);
        }
    }

    private int cleanupEvents() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(eventRetentionDays);
        return eventMapper.delete(new LambdaQueryWrapper<WorkflowRunEvent>()
                .lt(WorkflowRunEvent::getCreatedAt, cutoff));
    }

    private int cleanupRuns() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(runRetentionDays);
        List<WorkflowRun> runs = runMapper.selectList(new LambdaQueryWrapper<WorkflowRun>()
                .lt(WorkflowRun::getCreatedAt, cutoff)
                .in(WorkflowRun::getStatus, List.of("success", "partial_success", "failed", "cancelled"))
                .last("LIMIT " + BATCH_SIZE));
        int deleted = 0;
        for (WorkflowRun run : runs) {
            artifactMapper.delete(new LambdaQueryWrapper<WorkflowArtifact>()
                    .eq(WorkflowArtifact::getRunId, run.getId()));
            eventMapper.delete(new LambdaQueryWrapper<WorkflowRunEvent>()
                    .eq(WorkflowRunEvent::getRunId, run.getId()));
            stepMapper.delete(new LambdaQueryWrapper<WorkflowStepRun>()
                    .eq(WorkflowStepRun::getRunId, run.getId()));
            runMapper.deleteById(run.getId());
            deleted++;
        }
        return deleted;
    }
}
