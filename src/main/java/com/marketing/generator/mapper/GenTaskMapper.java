package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.GenTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface GenTaskMapper extends BaseMapper<GenTask> {

    /**
     * 原子领取排队任务：只有仍为 PENDING 时才能成功。
     */
    @Update("UPDATE gen_task SET status = 'RUNNING', locked_by = #{owner}, "
            + "locked_until = DATE_ADD(NOW(), INTERVAL 10 MINUTE), "
            + "attempt_count = attempt_count + 1, last_error = NULL, update_time = NOW() "
            + "WHERE id = #{id} AND status = 'PENDING'")
    int claimForExecution(@Param("id") Long id, @Param("owner") String owner);

    /**
     * 完成队列任务（幂等：只允许从 RUNNING 迁移）。
     */
    @Update("UPDATE gen_task SET status = 'SUCCESS', locked_by = NULL, locked_until = NULL, "
            + "finish_time = NOW(), duration_ms = #{durationMs}, update_time = NOW() "
            + "WHERE id = #{id} AND status = 'RUNNING'")
    int finishSuccess(@Param("id") Long id, @Param("durationMs") Long durationMs);

    @Update("UPDATE gen_task SET status = 'FAILED', locked_by = NULL, locked_until = NULL, "
            + "error_msg = #{error}, last_error = #{error}, finish_time = NOW(), "
            + "duration_ms = #{durationMs}, update_time = NOW() "
            + "WHERE id = #{id} AND status = 'RUNNING'")
    int finishFailed(@Param("id") Long id,
                     @Param("error") String error,
                     @Param("durationMs") Long durationMs);

    /**
     * 回收长时间停留在 RUNNING、但未提交第三方任务 ID 且未持有队列租约的僵尸任务。
     * 视频类任务由 VideoStatusScheduler 按 third_party_task_id 单独轮询，不在此处处理。
     */
    @Update("UPDATE gen_task SET status = 'FAILED', locked_by = NULL, locked_until = NULL, "
            + "error_msg = #{error}, last_error = #{error}, finish_time = NOW(), "
            + "duration_ms = TIMESTAMPDIFF(SECOND, create_time, NOW()) * 1000, update_time = NOW() "
            + "WHERE status = 'RUNNING' AND third_party_task_id IS NULL AND locked_until IS NULL "
            + "AND create_time < DATE_SUB(NOW(), INTERVAL #{minutes} MINUTE)")
    int failStaleRunningWithoutThirdParty(@Param("minutes") int minutes,
                                          @Param("error") String error);

    /**
     * 失败后重新排队（指数退避）。
     */
    @Update("UPDATE gen_task SET status = 'PENDING', locked_by = NULL, locked_until = NULL, "
            + "next_retry_at = #{nextRetryAt}, last_error = #{error}, update_time = NOW() "
            + "WHERE id = #{id} AND status = 'RUNNING'")
    int reschedule(@Param("id") Long id,
                   @Param("nextRetryAt") LocalDateTime nextRetryAt,
                   @Param("error") String error);

    /**
     * 扫描租约过期的 RUNNING 任务（进程崩溃/卡死恢复）。
     */
    @Select("SELECT * FROM gen_task WHERE status = 'RUNNING' "
            + "AND locked_until IS NOT NULL AND locked_until < NOW() LIMIT #{limit}")
    List<GenTask> selectStaleRunning(@Param("limit") int limit);

    /**
     * 查询到期的 PENDING 队列任务（next_retry_at 非空表示由队列管理）。
     */
    @Select("SELECT id FROM gen_task WHERE status = 'PENDING' AND next_retry_at IS NOT NULL "
            + "AND next_retry_at <= NOW() ORDER BY next_retry_at ASC, id ASC LIMIT #{limit}")
    List<Long> selectDuePendingIds(@Param("limit") int limit);

    /**
     * 领取 RUNNING 的视频类任务，避免多实例重复查询/下载/通知。
     */
    @Update("UPDATE gen_task SET locked_by = #{owner}, "
            + "locked_until = DATE_ADD(NOW(), INTERVAL 3 MINUTE), update_time = NOW() "
            + "WHERE id = #{id} AND status = 'RUNNING' "
            + "AND (locked_until IS NULL OR locked_until < NOW())")
    int claimRunning(@Param("id") Long id, @Param("owner") String owner);

    /**
     * 条件完成 RUNNING 任务，返回 1 表示本实例成功写入（用于通知幂等）。
     */
    @Update("UPDATE gen_task SET status = 'SUCCESS', locked_by = NULL, locked_until = NULL, "
            + "finish_time = NOW(), duration_ms = #{durationMs}, update_time = NOW() "
            + "WHERE id = #{id} AND status = 'RUNNING'")
    int completeRunning(@Param("id") Long id, @Param("durationMs") Long durationMs);

    @Update("UPDATE gen_task SET status = 'FAILED', locked_by = NULL, locked_until = NULL, "
            + "error_msg = #{error}, last_error = #{error}, finish_time = NOW(), "
            + "duration_ms = #{durationMs}, update_time = NOW() "
            + "WHERE id = #{id} AND status = 'RUNNING'")
    int failRunning(@Param("id") Long id,
                    @Param("error") String error,
                    @Param("durationMs") Long durationMs);

    /**
     * B3 请求取消运行中任务：置取消信号，由执行检查点消费后迁移为 CANCELLED。
     * 返回 1 表示成功置位（任务当前确为 RUNNING）。
     */
    @Update("UPDATE gen_task SET cancel_requested = 1, update_time = NOW() "
            + "WHERE id = #{id} AND status = 'RUNNING'")
    int requestCancel(@Param("id") Long id);

    /**
     * B3 取消信号被检查点消费：将 RUNNING 任务置为 CANCELLED 并清零信号（幂等：仅 RUNNING 可迁移）。
     */
    @Update("UPDATE gen_task SET status = 'CANCELLED', cancel_requested = 0, "
            + "locked_by = NULL, locked_until = NULL, next_retry_at = NULL, "
            + "finish_time = NOW(), duration_ms = #{durationMs}, "
            + "error_msg = '用户取消', last_error = '用户取消', update_time = NOW() "
            + "WHERE id = #{id} AND status = 'RUNNING'")
    int finishCancelled(@Param("id") Long id, @Param("durationMs") Long durationMs);

    /**
     * B3 死信计数：达到最大重试次数后仍失败的任务。
     */
    @Select("SELECT COUNT(*) FROM gen_task WHERE status = 'FAILED' AND attempt_count >= #{maxAttempts}")
    long countDeadLetters(@Param("maxAttempts") int maxAttempts);
}
