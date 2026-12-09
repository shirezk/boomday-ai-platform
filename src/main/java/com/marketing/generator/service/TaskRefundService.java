package com.marketing.generator.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.SysPointsLog;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.SysPointsLogMapper;
import com.marketing.generator.mapper.SysUserMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 任务失败积分补偿。
 * <p>
 * 以任务为最小退款单元：汇总该任务的全部消费流水，减去已退金额后一次性退回，
 * 并通过 {@code gen_task.refunded_points} 的条件更新保证并发下只退一次。
 */
@Slf4j
@Service
public class TaskRefundService {

    private static final String TYPE_CONSUME = "consume";
    private static final String TYPE_REFUND = "refund";

    private final GenTaskMapper genTaskMapper;
    private final SysPointsLogMapper pointsLogMapper;
    private final SysUserMapper sysUserMapper;
    private final NotificationService notificationService;

    public TaskRefundService(GenTaskMapper genTaskMapper,
                             SysPointsLogMapper pointsLogMapper,
                             SysUserMapper sysUserMapper,
                             NotificationService notificationService) {
        this.genTaskMapper = genTaskMapper;
        this.pointsLogMapper = pointsLogMapper;
        this.sysUserMapper = sysUserMapper;
        this.notificationService = notificationService;
    }

    /**
     * 按任务退回尚未退回的积分。
     *
     * @return 本次实际退回积分，0 表示无需退款或已被其它线程处理
     */
    @Transactional
    public int refundTask(Long taskId, Long userId, String reason) {
        if (taskId == null) {
            return 0;
        }
        GenTask task = genTaskMapper.selectById(taskId);
        if (task == null || task.getUserId() == null) {
            return 0;
        }
        if (userId != null && !userId.equals(task.getUserId())) {
            log.warn("拒绝退款：任务归属不匹配 taskId={}, taskUserId={}, operator={}",
                    taskId, task.getUserId(), userId);
            return 0;
        }
        int refunded = task.getRefundedPoints() == null ? 0 : task.getRefundedPoints();
        int consumed = consumedPoints(taskId);
        int refund = consumed - refunded;
        if (refund <= 0) {
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();
        int updated = genTaskMapper.update(null, new UpdateWrapper<GenTask>()
                .eq("id", taskId)
                .eq("refunded_points", refunded)
                .set("refunded_points", refunded + refund)
                .set("points_refunded_at", now)
                .set("update_time", now));
        if (updated == 0) {
            // 并发退款已被其它线程领取
            return 0;
        }

        sysUserMapper.update(null, new UpdateWrapper<SysUser>()
                .eq("id", task.getUserId())
                .setSql("points = COALESCE(points, 0) + " + refund)
                // 退款同时回冲累计消耗，保证用户画像中的消耗统计与实际一致
                .setSql("total_credit_consumed = GREATEST(COALESCE(total_credit_consumed, 0) - " + refund + ", 0)"));
        SysUser user = sysUserMapper.selectById(task.getUserId());
        int balanceAfter = user == null || user.getPoints() == null ? 0 : user.getPoints();

        SysPointsLog pointsLog = new SysPointsLog();
        pointsLog.setUserId(task.getUserId());
        pointsLog.setChangeAmount(refund);
        pointsLog.setOriginalAmount(refund);
        pointsLog.setDiscount(BigDecimal.ONE);
        pointsLog.setBalanceAfter(balanceAfter);
        pointsLog.setType(TYPE_REFUND);
        pointsLog.setRefTaskId(taskId);
        pointsLog.setModule("refund");
        pointsLog.setCreatedBy(SecurityUtil.currentUserId());
        pointsLog.setRemark(StringUtils.hasText(reason) ? "失败退回：" + reason : "任务失败退回积分");
        pointsLogMapper.insert(pointsLog);

        try {
            notificationService.notifyWithBiz(task.getUserId(), "refund", "积分已退回",
                    "任务处理未成功，已退回 " + refund + " 积分，可在积分明细查看。",
                    "task", taskId, false);
        } catch (Exception e) {
            log.warn("退款通知写入失败 taskId={}: {}", taskId, e.getMessage());
        }
        log.info("任务积分已退回 taskId={}, userId={}, refund={}", taskId, task.getUserId(), refund);
        return refund;
    }

    /**
     * 汇总任务已消费积分（消费流水为负数，取绝对值）。
     */
    private int consumedPoints(Long taskId) {
        List<SysPointsLog> logs = pointsLogMapper.selectList(new LambdaQueryWrapper<SysPointsLog>()
                .eq(SysPointsLog::getRefTaskId, taskId)
                .eq(SysPointsLog::getType, TYPE_CONSUME));
        if (logs == null || logs.isEmpty()) {
            return 0;
        }
        int sum = 0;
        for (SysPointsLog log : logs) {
            if (log.getChangeAmount() != null && log.getChangeAmount() < 0) {
                sum += -log.getChangeAmount();
            }
        }
        return sum;
    }
}
