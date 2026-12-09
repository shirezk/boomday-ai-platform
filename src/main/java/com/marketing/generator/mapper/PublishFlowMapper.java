package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.PublishFlow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface PublishFlowMapper extends BaseMapper<PublishFlow> {

    /**
     * 查询到期待发布的发布流（审核通过且未被领取）。
     */
    @Select("SELECT id FROM publish_flow "
            + "WHERE status = 'pending' AND audit_status = 'passed' "
            + "AND (scheduled_at IS NULL OR scheduled_at <= NOW()) "
            + "AND (next_retry_at IS NULL OR next_retry_at <= NOW()) "
            + "ORDER BY scheduled_at ASC, id ASC LIMIT #{limit}")
    List<Long> selectDueIds(@Param("limit") int limit);

    /**
     * 原子领取发布流：只有状态仍为待执行时才能更新成功。
     * ignoreSchedule=1 用于手动触发/重试，忽略定时时间与重试时间限制。
     */
    @Update("UPDATE publish_flow SET status = 'publishing', locked_by = #{lockedBy}, "
            + "locked_until = DATE_ADD(NOW(), INTERVAL 5 MINUTE), "
            + "attempt_count = attempt_count + 1, last_error = NULL, updated_at = NOW() "
            + "WHERE id = #{id} AND audit_status = 'passed' "
            + "AND status IN ('pending','failed','partial_success') "
            + "AND (#{ignoreSchedule} = 1 OR scheduled_at IS NULL OR scheduled_at <= NOW()) "
            + "AND (#{ignoreSchedule} = 1 OR next_retry_at IS NULL OR next_retry_at <= NOW())")
    int claimForExecution(@Param("id") Long id,
                          @Param("lockedBy") String lockedBy,
                          @Param("ignoreSchedule") int ignoreSchedule);

    /**
     * 查询租约已过期但状态仍为 publishing 的发布流，用于故障恢复/异步状态轮询。
     */
    @Select("SELECT * FROM publish_flow "
            + "WHERE status = 'publishing' AND locked_until IS NOT NULL AND locked_until < NOW() "
            + "ORDER BY locked_until ASC LIMIT #{limit}")
    List<PublishFlow> selectExpiredLeases(@Param("limit") int limit);

    /**
     * 绑定 AiToEarn 发布流ID，并把租约延长 2 分钟用于轮询异步结果。
     */
    @Update("UPDATE publish_flow SET remote_flow_id = #{remoteFlowId}, "
            + "locked_until = DATE_ADD(NOW(), INTERVAL 2 MINUTE), updated_at = NOW() "
            + "WHERE id = #{id}")
    int bindRemoteFlow(@Param("id") Long id, @Param("remoteFlowId") Long remoteFlowId);

    /**
     * 延长轮询租约。这里不刷新 updated_at，保留领取执行时间用于超时判断。
     */
    @Update("UPDATE publish_flow SET locked_until = DATE_ADD(NOW(), INTERVAL 2 MINUTE) "
            + "WHERE id = #{id}")
    int extendLease(@Param("id") Long id);

    /**
     * 结束一次执行并写入最终状态/重试时间/错误信息，同时释放租约。
     */
    @Update("UPDATE publish_flow SET status = #{status}, locked_by = NULL, locked_until = NULL, "
            + "next_retry_at = #{nextRetryAt}, last_error = #{lastError}, updated_at = NOW() "
            + "WHERE id = #{id}")
    int finishExecution(@Param("id") Long id,
                        @Param("status") String status,
                        @Param("nextRetryAt") LocalDateTime nextRetryAt,
                        @Param("lastError") String lastError);

    /**
     * 取消发布流：仅 pending / paused 可取消，释放租约并清空重试时间。返回受影响行数（0 表示状态不允许）。
     */
    @Update("UPDATE publish_flow SET status = 'cancelled', locked_by = NULL, locked_until = NULL, "
            + "next_retry_at = NULL, updated_at = NOW() "
            + "WHERE id = #{id} AND user_id = #{userId} AND status IN ('pending','paused')")
    int cancelIfPending(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 暂停发布流：仅 pending 可暂停（暂停后调度器不再领取）。
     */
    @Update("UPDATE publish_flow SET status = 'paused', locked_by = NULL, locked_until = NULL, "
            + "updated_at = NOW() WHERE id = #{id} AND user_id = #{userId} AND status = 'pending'")
    int pauseIfPending(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 强制取消发布流：用于用户从任务历史取消尚未结束的发布流（含 publishing 状态）。
     * 已完成、部分成功与已取消的发布流不会再被调度器领取，因此不重复取消。
     */
    @Update("UPDATE publish_flow SET status = 'cancelled', locked_by = NULL, locked_until = NULL, "
            + "next_retry_at = NULL, last_error = #{reason}, updated_at = NOW() "
            + "WHERE id = #{id} AND user_id = #{userId} "
            + "AND status NOT IN ('completed','partial_success','cancelled')")
    int cancelForce(@Param("id") Long id,
                    @Param("userId") Long userId,
                    @Param("reason") String reason);

    /**
     * 恢复发布流：paused -> pending，并清空重试时间使其可被调度器重新评估。
     */
    @Update("UPDATE publish_flow SET status = 'pending', next_retry_at = NULL, updated_at = NOW() "
            + "WHERE id = #{id} AND user_id = #{userId} AND status = 'paused'")
    int resumeIfPaused(@Param("id") Long id, @Param("userId") Long userId);
}
