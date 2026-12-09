package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.QueueStatsVO;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.QueueJobLog;

import java.util.List;

/**
 * 队列监控服务
 */
public interface QueueMonitorService {

    /**
     * 队列统计
     */
    QueueStatsVO getStats();

    /**
     * 任务列表分页
     */
    Page<QueueJobLog> listJobs(String queueName, String status, int page, int size);

    /**
     * 重试失败任务
     */
    void retry(Long jobId);

    /**
     * 队列名称列表
     */
    List<String> listQueueNames();

    /**
     * B3 死信任务分页：达到最大重试次数后仍失败的任务（失败隔离视图）。
     */
    Page<GenTask> listDeadLetters(int page, int size);

    /**
     * B3 死信任务数量（用于告警阈值判断）。
     */
    long deadLetterCount();

    /**
     * 批量重试死信任务，返回成功与失败数量。
     */
    java.util.Map<String, Object> batchRetryDeadLetters(List<Long> ids);

    /**
     * 批量丢弃死信任务（置为已取消，移除失败隔离视图）。
     */
    java.util.Map<String, Object> batchDiscardDeadLetters(List<Long> ids);
}
