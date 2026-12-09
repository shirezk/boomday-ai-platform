package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.TaskCancelledException;
import com.marketing.generator.common.TaskLabelUtil;
import com.marketing.generator.engine.GenerationEngine;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.TaskQueueService;
import com.marketing.generator.service.TaskRefundService;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 统一任务队列服务实现。
 * <p>
 * 基于 @Async + 数据库状态管理，不引入外部消息队列；通过条件更新原子领取，
 * 失败指数退避重试，租约过期由 {@link com.marketing.generator.scheduler.TaskRecoveryScheduler} 恢复。
 */
@Slf4j
@Service
public class TaskQueueServiceImpl implements TaskQueueService {

    private static final int MAX_ATTEMPTS = 3;
    private static final int BATCH = 20;
    // 非队列管理的 RUNNING 任务超时阈值：超过后自动置为失败，避免长期显示执行中
    private static final int STALE_RUNNING_TIMEOUT_MINUTES = 60;
    private static final String OWNER = "task-" + UUID.randomUUID().toString().substring(0, 8);

    private final GenTaskMapper genTaskMapper;
    private final GenerationEngine generationEngine;
    private final MeterRegistry meterRegistry;
    private final NotificationService notificationService;
    private final TaskRefundService taskRefundService;

    @Autowired
    @Lazy
    private TaskQueueServiceImpl self;

    public TaskQueueServiceImpl(GenTaskMapper genTaskMapper,
                                GenerationEngine generationEngine,
                                MeterRegistry meterRegistry,
                                NotificationService notificationService,
                                TaskRefundService taskRefundService) {
        this.genTaskMapper = genTaskMapper;
        this.generationEngine = generationEngine;
        this.meterRegistry = meterRegistry;
        this.notificationService = notificationService;
        this.taskRefundService = taskRefundService;
    }

    @Override
    public void enqueue(GenTask task) {
        if (task.getModule() == null || task.getModule().isBlank()) {
            task.setModule("marketing");
        }
        task.setStatus("PENDING");
        task.setAttemptCount(0);
        // next_retry_at 非空表示该任务由队列管理，供恢复调度器兜底派发
        task.setNextRetryAt(LocalDateTime.now());
        if (task.getCreateTime() == null) {
            task.setCreateTime(LocalDateTime.now());
        }
        genTaskMapper.insert(task);
        meterRegistry.counter("marketgen.task.enqueued", "module", task.getModule()).increment();
        log.info("任务入队, taskId={}, module={}", task.getId(), task.getModule());
        self.processAsync(task.getId());
    }

    @Override
    public void cancel(Long taskId) {
        GenTask task = requireTask(taskId);
        String status = task.getStatus();
        if ("PENDING".equals(status)) {
            GenTask update = new GenTask();
            update.setId(taskId);
            update.setStatus("CANCELLED");
            update.setCancelRequested(0);
            update.setNextRetryAt(null);
            update.setFinishTime(LocalDateTime.now());
            genTaskMapper.updateById(update);
            log.info("排队任务已取消, taskId={}", taskId);
            return;
        }
        if ("RUNNING".equals(status)) {
            // B3：运行中任务无法直接中断，置取消信号，由执行检查点消费后迁移为 CANCELLED
            int updated = genTaskMapper.requestCancel(taskId);
            if (updated == 0) {
                throw new BusinessException(400, "任务状态已变化，取消失败, 当前状态: " + status);
            }
            log.info("运行中任务已请求取消，将在执行检查点终止, taskId={}", taskId);
            return;
        }
        throw new BusinessException(400, "仅排队中(PENDING)或运行中(RUNNING)的任务可取消, 当前状态: " + status);
    }

    @Override
    public boolean isCancelRequested(Long taskId) {
        if (taskId == null) {
            return false;
        }
        GenTask task = genTaskMapper.selectById(taskId);
        return task != null && task.getCancelRequested() != null && task.getCancelRequested() == 1;
    }

    @Override
    public void checkCancelled(Long taskId) {
        if (isCancelRequested(taskId)) {
            throw new TaskCancelledException("任务被用户取消, taskId=" + taskId);
        }
    }

    @Override
    public void retry(Long taskId) {
        GenTask task = requireTask(taskId);
        if (!"FAILED".equals(task.getStatus())) {
            throw new BusinessException(400, "仅失败(FAILED)的任务可重试, 当前状态: " + task.getStatus());
        }
        GenTask update = new GenTask();
        update.setId(taskId);
        update.setStatus("PENDING");
        update.setErrorMsg(null);
        update.setLastError(null);
        update.setNextRetryAt(LocalDateTime.now());
        update.setFinishTime(null);
        genTaskMapper.updateById(update);
        log.info("任务重试, taskId={}", taskId);
        self.processAsync(taskId);
    }

    @Override
    public int getQueueDepth(String module) {
        Long count = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .eq(GenTask::getModule, module)
                .eq(GenTask::getStatus, "PENDING"));
        return count == null ? 0 : count.intValue();
    }

    @Override
    public int recoverAndDispatch() {
        int processed = reapStaleRunning(STALE_RUNNING_TIMEOUT_MINUTES);
        List<GenTask> stale = genTaskMapper.selectStaleRunning(BATCH);
        if (stale != null) {
            for (GenTask task : stale) {
                int attempts = task.getAttemptCount() == null ? 0 : task.getAttemptCount();
                if (attempts >= MAX_ATTEMPTS) {
                    genTaskMapper.finishFailed(task.getId(), "任务执行超时且已达重试上限", durationOf(task));
                    meterRegistry.counter("marketgen.task.completed", "result", "failed").increment();
                } else {
                    genTaskMapper.reschedule(task.getId(), LocalDateTime.now(), "任务执行租约过期，重新排队");
                    meterRegistry.counter("marketgen.task.retried", "reason", "lease_expired").increment();
                }
                processed++;
            }
        }
        List<Long> dueIds = genTaskMapper.selectDuePendingIds(BATCH);
        if (dueIds != null) {
            for (Long id : dueIds) {
                self.processAsync(id);
                processed++;
            }
        }
        return processed;
    }

    @Override
    public int reapStaleRunning(int timeoutMinutes) {
        if (timeoutMinutes <= 0) {
            return 0;
        }
        int reaped = genTaskMapper.failStaleRunningWithoutThirdParty(
                timeoutMinutes, "任务执行超时，已自动终止，请重试");
        if (reaped > 0) {
            log.warn("回收长时间未完成的 RUNNING 任务 {} 个, 超时阈值={}分钟", reaped, timeoutMinutes);
        }
        return reaped;
    }

    /**
     * 异步执行任务：原子领取成功才执行，避免多实例/重复提交导致重复执行。
     */
    @Async("videoTaskExecutor")
    public void processAsync(Long taskId) {
        if (genTaskMapper.claimForExecution(taskId, OWNER) == 0) {
            log.info("任务已被领取或状态非 PENDING, 跳过执行, taskId={}", taskId);
            return;
        }
        GenTask task = genTaskMapper.selectById(taskId);
        if (task == null) {
            log.warn("任务不存在, taskId={}", taskId);
            return;
        }
        // B3 执行前检查点：领取后若已被请求取消，直接终止，不调用引擎消耗模型额度
        if (isCancelRequested(taskId)) {
            genTaskMapper.finishCancelled(taskId, durationOf(task));
            refundCancelled(task);
            recordResult(task, "cancelled", System.currentTimeMillis());
            log.info("任务在执行前被取消, taskId={}", taskId);
            return;
        }
        MDC.put("taskId", String.valueOf(taskId));
        long start = System.currentTimeMillis();
        try {
            generationEngine.routeAndProcess(task);
            // B3 执行后检查点：运行期间被取消的，丢弃结果并置 CANCELLED（不计失败、不重试）
            if (isCancelRequested(taskId)) {
                genTaskMapper.finishCancelled(taskId, durationOf(task));
                refundCancelled(task);
                recordResult(task, "cancelled", start);
                log.info("任务在执行后被取消，结果已丢弃, taskId={}", taskId);
            } else {
                genTaskMapper.finishSuccess(taskId, durationOf(task));
                recordResult(task, "success", start);
                notifyTaskResult(task, true, null);
                log.info("任务执行成功, taskId={}", taskId);
            }
        } catch (TaskCancelledException e) {
            genTaskMapper.finishCancelled(taskId, durationOf(task));
            refundCancelled(task);
            recordResult(task, "cancelled", start);
            log.info("任务在执行中被取消, taskId={}", taskId);
        } catch (Exception e) {
            log.error("任务执行失败, taskId={}", taskId, e);
            handleFailure(task, e.getMessage());
            recordResult(task, "failed", start);
        } finally {
            MDC.remove("taskId");
        }
    }

    private void recordResult(GenTask task, String result, long start) {
        try {
            String module = task.getModule() == null ? "unknown" : task.getModule();
            meterRegistry.counter("marketgen.task.completed", "result", result, "module", module).increment();
            meterRegistry.timer("marketgen.task.duration", "module", module)
                    .record(System.currentTimeMillis() - start, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            log.debug("记录任务指标失败: {}", e.getMessage());
        }
    }

    private void handleFailure(GenTask task, String errorMsg) {
        GenTask latest = genTaskMapper.selectById(task.getId());
        int attempts = latest != null && latest.getAttemptCount() != null
                ? latest.getAttemptCount() : 1;
        String error = errorMsg == null ? "未知错误" : errorMsg;
        if (attempts < MAX_ATTEMPTS) {
            LocalDateTime nextRetryAt = LocalDateTime.now().plusMinutes((long) Math.pow(2, attempts));
            genTaskMapper.reschedule(task.getId(), nextRetryAt, error);
            meterRegistry.counter("marketgen.task.retried", "reason", "execution_error").increment();
            log.warn("任务失败，{} 后重试, taskId={}, attempts={}", nextRetryAt, task.getId(), attempts);
        } else {
            genTaskMapper.finishFailed(task.getId(), error, durationOf(task));
            try {
                taskRefundService.refundTask(task.getId(), task.getUserId(), "任务重试耗尽");
            } catch (Exception refundError) {
                log.warn("任务失败退款异常 taskId={}: {}", task.getId(), refundError.getMessage());
            }
            notifyTaskResult(task, false, error);
        }
    }

    /**
     * 任务取消后按任务退回未消耗的积分，保证取消与失败口径一致。
     */
    private void refundCancelled(GenTask task) {
        if (task == null) {
            return;
        }
        try {
            taskRefundService.refundTask(task.getId(), task.getUserId(), "任务已取消");
        } catch (Exception e) {
            log.warn("任务取消失败退款异常 taskId={}: {}", task.getId(), e.getMessage());
        }
    }

    /**
     * 任务终态写入站内通知；子任务不单独通知，避免一次生成产生多条消息。
     */
    private void notifyTaskResult(GenTask task, boolean success, String errorMsg) {
        if (task == null || task.getUserId() == null || task.getParentTaskId() != null) {
            return;
        }
        try {
            String title = TaskLabelUtil.title(task, success);
            String content = success
                    ? "任务已处理完成，可前往任务历史查看结果。"
                    : "任务处理失败：" + (errorMsg == null ? "未知错误" : errorMsg);
            notificationService.notifyWithBiz(task.getUserId(), "task", title, content,
                    "task", task.getId(), false);
        } catch (Exception e) {
            log.warn("写入任务通知失败, taskId={}: {}", task.getId(), e.getMessage());
        }
    }

    private Long durationOf(GenTask task) {
        LocalDateTime start = task.getCreateTime();
        if (start == null) {
            return null;
        }
        return Duration.between(start, LocalDateTime.now()).toMillis();
    }

    private GenTask requireTask(Long taskId) {
        GenTask task = genTaskMapper.selectById(taskId);
        if (task == null) {
            throw new BusinessException(404, "任务不存在");
        }
        return task;
    }
}
