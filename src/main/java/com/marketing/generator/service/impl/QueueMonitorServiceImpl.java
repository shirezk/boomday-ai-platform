package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.QueueStatsVO;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.QueueJobLog;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.QueueJobLogMapper;
import com.marketing.generator.service.QueueMonitorService;
import com.marketing.generator.service.TaskQueueService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class QueueMonitorServiceImpl implements QueueMonitorService {

    private static final List<String> QUEUE_NAMES = Arrays.asList(
            "content-generate", "publish", "video-process", "agent-task"
    );
    /** 与 TaskQueueServiceImpl 保持一致：达到该重试次数仍失败即进入死信视图。 */
    private static final int MAX_ATTEMPTS = 3;

    private final QueueJobLogMapper queueJobLogMapper;
    private final GenTaskMapper genTaskMapper;
    private final TaskQueueService taskQueueService;

    public QueueMonitorServiceImpl(QueueJobLogMapper queueJobLogMapper,
                                   GenTaskMapper genTaskMapper,
                                   TaskQueueService taskQueueService) {
        this.queueJobLogMapper = queueJobLogMapper;
        this.genTaskMapper = genTaskMapper;
        this.taskQueueService = taskQueueService;
    }

    @Override
    public QueueStatsVO getStats() {
        List<QueueJobLog> all = queueJobLogMapper.selectList(null);
        return buildStats(all);
    }

    @Override
    public Page<QueueJobLog> listJobs(String queueName, String status, int page, int size) {
        LambdaQueryWrapper<QueueJobLog> wrapper = new LambdaQueryWrapper<>();
        if (queueName != null && !queueName.trim().isEmpty()) {
            wrapper.eq(QueueJobLog::getQueueName, queueName.trim());
        }
        if (status != null && !status.trim().isEmpty()) {
            wrapper.eq(QueueJobLog::getStatus, status.trim());
        }
        wrapper.orderByDesc(QueueJobLog::getCreatedAt);
        return queueJobLogMapper.selectPage(new Page<>(page, size), wrapper);
    }

    @Override
    public void retry(Long jobId) {
        if (jobId == null) {
            throw new BusinessException("任务ID不能为空");
        }
        QueueJobLog log = queueJobLogMapper.selectById(jobId);
        if (log == null) {
            throw new BusinessException("队列任务不存在: " + jobId);
        }
        log.setStatus("pending");
        log.setError(null);
        log.setStartedAt(null);
        log.setFinishedAt(null);
        log.setDurationMs(null);
        queueJobLogMapper.updateById(log);

        if (log.getJobId() != null && !log.getJobId().trim().isEmpty()) {
            try {
                Long taskId = Long.parseLong(log.getJobId().trim());
                taskQueueService.retry(taskId);
            } catch (NumberFormatException e) {
                throw new BusinessException("任务ID格式无效，无法重试: " + log.getJobId());
            }
        }
    }

    @Override
    public List<String> listQueueNames() {
        return QUEUE_NAMES;
    }

    @Override
    public Page<GenTask> listDeadLetters(int page, int size) {
        int p = page > 0 ? page : 1;
        int s = size > 0 ? size : 20;
        QueryWrapper<GenTask> wrapper = new QueryWrapper<GenTask>()
                .eq("status", "FAILED")
                .ge("attempt_count", MAX_ATTEMPTS)
                .orderByDesc("update_time");
        return genTaskMapper.selectPage(new Page<>(p, s), wrapper);
    }

    @Override
    public long deadLetterCount() {
        return genTaskMapper.countDeadLetters(MAX_ATTEMPTS);
    }

    @Override
    public Map<String, Object> batchRetryDeadLetters(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择需要重试的任务");
        }
        int success = 0;
        int failed = 0;
        for (Long id : ids) {
            if (id == null) {
                failed++;
                continue;
            }
            try {
                taskQueueService.retry(id);
                success++;
            } catch (Exception e) {
                failed++;
            }
        }
        Map<String, Object> result = new HashMap<>();
        result.put("success", success);
        result.put("failed", failed);
        result.put("total", ids.size());
        return result;
    }

    @Override
    public Map<String, Object> batchDiscardDeadLetters(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择需要丢弃的任务");
        }
        int success = 0;
        int failed = 0;
        for (Long id : ids) {
            GenTask task = id == null ? null : genTaskMapper.selectById(id);
            if (task == null || !"FAILED".equals(task.getStatus())) {
                failed++;
                continue;
            }
            GenTask update = new GenTask();
            update.setId(id);
            update.setStatus("CANCELLED");
            update.setUpdateTime(java.time.LocalDateTime.now());
            genTaskMapper.updateById(update);
            success++;
        }
        Map<String, Object> result = new HashMap<>();
        result.put("success", success);
        result.put("failed", failed);
        result.put("total", ids.size());
        return result;
    }

    private QueueStatsVO buildStats(List<QueueJobLog> all) {
        QueueStatsVO stats = new QueueStatsVO();
        long total = all.size();
        long pending = 0;
        long running = 0;
        long success = 0;
        long failed = 0;
        long durationSum = 0;
        long durationCount = 0;

        Map<String, QueueStatsVO.QueueStatItem> itemMap = new HashMap<>();
        for (String name : QUEUE_NAMES) {
            QueueStatsVO.QueueStatItem item = new QueueStatsVO.QueueStatItem();
            item.setQueueName(name);
            itemMap.put(name, item);
        }

        for (QueueJobLog log : all) {
            String st = log.getStatus() == null ? "" : log.getStatus();
            switch (st) {
                case "pending":
                    pending++;
                    break;
                case "running":
                    running++;
                    break;
                case "success":
                    success++;
                    break;
                case "failed":
                    failed++;
                    break;
                default:
                    break;
            }
            if (log.getDurationMs() != null) {
                durationSum += log.getDurationMs();
                durationCount++;
            }

            QueueStatsVO.QueueStatItem item = itemMap.get(log.getQueueName());
            if (item != null) {
                applyItem(item, st, log.getDurationMs());
            } else {
                QueueStatsVO.QueueStatItem newItem = new QueueStatsVO.QueueStatItem();
                newItem.setQueueName(log.getQueueName());
                applyItem(newItem, st, log.getDurationMs());
                itemMap.put(log.getQueueName(), newItem);
            }
        }

        stats.setTotalJobs(total);
        stats.setPendingCount(pending);
        stats.setRunningCount(running);
        stats.setSuccessCount(success);
        stats.setFailedCount(failed);
        stats.setAvgDurationMs(durationCount > 0 ? durationSum / durationCount : 0L);
        stats.setFailureRate(total > 0 ? (double) failed / total * 100 : 0.0);

        List<QueueStatsVO.QueueStatItem> breakdown = new ArrayList<>();
        for (String name : QUEUE_NAMES) {
            QueueStatsVO.QueueStatItem item = itemMap.get(name);
            if (item != null) {
                breakdown.add(item);
            }
        }
        stats.setQueueBreakdown(breakdown);
        return stats;
    }

    private void applyItem(QueueStatsVO.QueueStatItem item, String status, Long durationMs) {
        item.setTotal(item.getTotal() + 1);
        if (status == null) {
            return;
        }
        switch (status) {
            case "pending":
                item.setPending(item.getPending() + 1);
                break;
            case "running":
                item.setRunning(item.getRunning() + 1);
                break;
            case "success":
                item.setSuccess(item.getSuccess() + 1);
                break;
            case "failed":
                item.setFailed(item.getFailed() + 1);
                break;
            default:
                break;
        }
        if (durationMs != null) {
            long curAvg = item.getAvgDurationMs();
            long count = item.getSuccess() + item.getFailed();
            if (count > 0) {
                item.setAvgDurationMs((curAvg * (count - 1) + durationMs) / count);
            } else {
                item.setAvgDurationMs(durationMs);
            }
        }
    }
}
