package com.marketing.generator.service;

import com.marketing.generator.entity.GenTask;

/**
 * 统一任务队列服务
 */
public interface TaskQueueService {

    /**
     * 提交任务到队列
     */
    void enqueue(GenTask task);

    /**
     * 取消任务：PENDING 立即置 CANCELLED；RUNNING 置取消信号，由执行检查点消费。
     */
    void cancel(Long taskId);

    /**
     * B3 执行检查点：若任务被请求取消则抛出 {@link com.marketing.generator.common.TaskCancelledException}。
     * 供任务执行边界及引擎处理器调用。
     */
    void checkCancelled(Long taskId);

    /**
     * B3 查询任务是否已被请求取消（取消信号位为 1）。
     */
    boolean isCancelRequested(Long taskId);

    /**
     * 重试失败任务
     */
    void retry(Long taskId);

    /**
     * 查询队列深度（按模块）
     */
    int getQueueDepth(String module);

    /**
     * 恢复租约过期的 RUNNING 任务，并派发到期的 PENDING 重试任务。
     *
     * @return 本轮恢复/派发的任务数量
     */
    int recoverAndDispatch();

    /**
     * 回收长时间停留在 RUNNING、但未提交第三方任务 ID 且非队列租约管理的僵尸任务，
     * 避免任务历史长期显示「执行中」。
     *
     * @param timeoutMinutes 超时阈值（分钟）
     * @return 本轮置为失败的任务数量
     */
    int reapStaleRunning(int timeoutMinutes);
}
