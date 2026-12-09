package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.promotion.CreatePromotionTaskDTO;
import com.marketing.generator.dto.promotion.PromotionAcceptVO;
import com.marketing.generator.dto.promotion.PromotionTaskVO;
import com.marketing.generator.dto.promotion.SettlementType;
import com.marketing.generator.entity.PromotionAccept;
import com.marketing.generator.entity.PromotionTask;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.PromotionAcceptMapper;
import com.marketing.generator.mapper.PromotionTaskMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.TaskMarketService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 任务市场/淘金广场服务实现
 *  - 任务列表（含剩余名额）、详情
 *  - 创建任务（扣保证金/总预算预留）
 *  - 接取任务（状态/名额/重复接取/粉丝数校验）
 *  - 提交发布内容URL
 *  - 我发布的任务 / 我接取的任务
 *  - 结算计算 calculateEarnings:
 *      CPS: 固定分成 pricePerUnit * 数量
 *      CPE: pricePerUnit * engagementCount
 *      CPM: pricePerUnit * (engagementCount / 1000)
 */
@Slf4j
@Service
public class TaskMarketServiceImpl implements TaskMarketService {

    private final PromotionTaskMapper promotionTaskMapper;
    private final PromotionAcceptMapper promotionAcceptMapper;
    private final SysUserMapper sysUserMapper;
    private final PointsService pointsService;
    private final NotificationService notificationService;

    public TaskMarketServiceImpl(PromotionTaskMapper promotionTaskMapper,
                                 PromotionAcceptMapper promotionAcceptMapper,
                                 SysUserMapper sysUserMapper,
                                 PointsService pointsService,
                                 NotificationService notificationService) {
        this.promotionTaskMapper = promotionTaskMapper;
        this.promotionAcceptMapper = promotionAcceptMapper;
        this.sysUserMapper = sysUserMapper;
        this.pointsService = pointsService;
        this.notificationService = notificationService;
    }

    @Override
    public Page<PromotionTaskVO> listTasks(String platform, String settlementType, String keyword, int page, int size) {
        Page<PromotionTask> modelPage = new Page<>(page <= 0 ? 1 : page, size <= 0 ? 10 : size);
        LambdaQueryWrapper<PromotionTask> wrapper = new LambdaQueryWrapper<PromotionTask>()
                // 仅展示开放中与进行中任务
                .in(PromotionTask::getStatus, "open", "in_progress")
                .orderByDesc(PromotionTask::getCreatedAt)
                .orderByDesc(PromotionTask::getId);
        if (StringUtils.hasText(platform)) {
            wrapper.eq(PromotionTask::getPlatform, platform);
        }
        if (StringUtils.hasText(settlementType)) {
            wrapper.eq(PromotionTask::getSettlementType, settlementType);
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(PromotionTask::getTitle, kw)
                    .or().like(PromotionTask::getDescription, kw));
        }
        promotionTaskMapper.selectPage(modelPage, wrapper);
        return toTaskVOPage(modelPage);
    }

    @Override
    public PromotionTaskVO getTaskDetail(Long taskId) {
        return PromotionTaskVO.from(requireTask(taskId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createTask(CreatePromotionTaskDTO dto, Long userId) {
        if (!SettlementType.isValid(dto.getSettlementType())) {
            throw new BusinessException(400, "结算类型非法，仅支持 CPS/CPE/CPM");
        }
        if (dto.getDeadline() == null || dto.getDeadline().isBefore(LocalDateTime.now())) {
            throw new BusinessException(400, "截止日期必须晚于当前时间");
        }
        if (dto.getMaxPerUser() == null || dto.getMaxPerUser() < 1) {
            dto.setMaxPerUser(1);
        }
        if (dto.getFanLimitMin() != null && dto.getFanLimitMax() != null
                && dto.getFanLimitMin() > dto.getFanLimitMax()) {
            throw new BusinessException(400, "粉丝数下限不能大于上限");
        }
        // 校验总预算与单价匹配：总预算应不少于单价（至少能结算 1 个单位）
        if (dto.getTotalBudget().compareTo(dto.getPricePerUnit()) < 0) {
            throw new BusinessException(400, "总预算不能小于单价");
        }

        // 发布任务时按总预算冻结积分（1 元 = 1 积分），避免预算超发与平台垫付
        int freezePoints = dto.getTotalBudget().setScale(0, RoundingMode.CEILING).intValue();
        int balance = pointsService.getBalance(userId);
        if (balance < freezePoints) {
            throw new BusinessException(400, "积分不足，发布该任务需要冻结 " + freezePoints + " 积分");
        }

        PromotionTask task = new PromotionTask();
        task.setTitle(dto.getTitle());
        task.setDescription(dto.getDescription());
        task.setPlatform(dto.getPlatform());
        task.setSettlementType(dto.getSettlementType());
        task.setPricePerUnit(dto.getPricePerUnit());
        task.setTotalBudget(dto.getTotalBudget());
        task.setFrozenPoints(freezePoints);
        task.setSettledPoints(0);
        task.setMaxPerUser(dto.getMaxPerUser());
        task.setFanLimitMin(dto.getFanLimitMin());
        task.setFanLimitMax(dto.getFanLimitMax());
        task.setDeadline(dto.getDeadline());
        task.setStatus("open");
        task.setCreatorId(userId);
        task.setAcceptedCount(0);
        task.setTotalSlots(dto.getTotalSlots());
        promotionTaskMapper.insert(task);
        if (freezePoints > 0) {
            pointsService.deductExact(userId, freezePoints, task.getId(), "任务市场预算冻结", "task_market");
        }
        log.info("创建推广任务 id={}, creatorId={}, budget={}, frozenPoints={}, settlement={}",
                task.getId(), userId, task.getTotalBudget(), freezePoints, task.getSettlementType());
        return task.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void acceptTask(Long taskId, Long userId) {
        PromotionTask task = requireTask(taskId);
        if (!"open".equals(task.getStatus()) && !"in_progress".equals(task.getStatus())) {
            throw new BusinessException(400, "任务当前状态为「" + statusLabel(task.getStatus()) + "」，暂不可接取");
        }
        if (task.getDeadline() != null && task.getDeadline().isBefore(LocalDateTime.now())) {
            throw new BusinessException(400, "任务已过截止日期");
        }
        int accepted = task.getAcceptedCount() == null ? 0 : task.getAcceptedCount();
        int total = task.getTotalSlots() == null ? 0 : task.getTotalSlots();
        if (accepted >= total) {
            throw new BusinessException(400, "任务名额已满");
        }
        int maxPerUser = task.getMaxPerUser() == null ? 1 : task.getMaxPerUser();
        Long existCount = promotionAcceptMapper.selectCount(
                new LambdaQueryWrapper<PromotionAccept>()
                        .eq(PromotionAccept::getTaskId, taskId)
                        .eq(PromotionAccept::getUserId, userId));
        if (existCount != null && existCount >= maxPerUser) {
            throw new BusinessException(400, "已超过该任务每人限接数(" + maxPerUser + ")");
        }

        // 粉丝数校验：若任务设置了粉丝上下限，则从用户信息中读取（如无字段则跳过）
        // 当前 SysUser 无粉丝数字段，此处保留扩展位，校验留待后续接入达人档案。
        // 不阻断接取流程。

        PromotionAccept accept = new PromotionAccept();
        accept.setTaskId(taskId);
        accept.setUserId(userId);
        accept.setContentUrl(null);
        accept.setEngagementCount(0);
        accept.setStatus("pending");
        accept.setEarnings(BigDecimal.ZERO);
        promotionAcceptMapper.insert(accept);

        // 任务已接取数 +1，达到上限自动转为进行中
        int newAccepted = accepted + 1;
        String newStatus = newAccepted >= total ? "in_progress" : task.getStatus();
        promotionTaskMapper.update(null, new LambdaUpdateWrapper<PromotionTask>()
                .eq(PromotionTask::getId, taskId)
                .setSql("accepted_count = accepted_count + 1")
                .set(PromotionTask::getStatus, newStatus));
        log.info("接取任务 taskId={}, userId={}, newAccepted={}", taskId, userId, newAccepted);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitContent(Long acceptId, String contentUrl, Long userId) {
        if (!StringUtils.hasText(contentUrl)) {
            throw new BusinessException(400, "请填写内容链接");
        }
        PromotionAccept accept = promotionAcceptMapper.selectById(acceptId);
        if (accept == null) {
            throw new BusinessException(404, "接取记录不存在");
        }
        if (!accept.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权操作他人接取记录");
        }
        if ("settled".equals(accept.getStatus()) || "approved".equals(accept.getStatus())) {
            throw new BusinessException(400, "当前状态为「" + statusLabel(accept.getStatus()) + "」，不允许重复提交");
        }
        promotionAcceptMapper.update(null, new LambdaUpdateWrapper<PromotionAccept>()
                .eq(PromotionAccept::getId, acceptId)
                .set(PromotionAccept::getContentUrl, contentUrl)
                .set(PromotionAccept::getStatus, "submitted"));
        log.info("提交内容URL acceptId={}, userId={}", acceptId, userId);
    }

    @Override
    public Page<PromotionTaskVO> myCreatedTasks(Long userId, int page, int size) {
        Page<PromotionTask> modelPage = new Page<>(page <= 0 ? 1 : page, size <= 0 ? 10 : size);
        LambdaQueryWrapper<PromotionTask> wrapper = new LambdaQueryWrapper<PromotionTask>()
                .eq(PromotionTask::getCreatorId, userId)
                .orderByDesc(PromotionTask::getCreatedAt)
                .orderByDesc(PromotionTask::getId);
        promotionTaskMapper.selectPage(modelPage, wrapper);
        return toTaskVOPage(modelPage);
    }

    @Override
    public Page<PromotionAcceptVO> myAcceptedTasks(Long userId, int page, int size) {
        Page<PromotionAccept> modelPage = new Page<>(page <= 0 ? 1 : page, size <= 0 ? 10 : size);
        LambdaQueryWrapper<PromotionAccept> wrapper = new LambdaQueryWrapper<PromotionAccept>()
                .eq(PromotionAccept::getUserId, userId)
                .orderByDesc(PromotionAccept::getCreatedAt)
                .orderByDesc(PromotionAccept::getId);
        promotionAcceptMapper.selectPage(modelPage, wrapper);

        Page<PromotionAcceptVO> result = new Page<>(modelPage.getCurrent(), modelPage.getSize(), modelPage.getTotal());
        List<PromotionAccept> records = modelPage.getRecords();
        if (records.isEmpty()) {
            result.setRecords(List.of());
            return result;
        }
        // 批量查询任务信息（标题/平台/结算类型/单价）
        List<Long> taskIds = records.stream().map(PromotionAccept::getTaskId).distinct().collect(Collectors.toList());
        Map<Long, PromotionTask> taskMap = new HashMap<>();
        if (!taskIds.isEmpty()) {
            List<PromotionTask> tasks = promotionTaskMapper.selectBatchIds(taskIds);
            for (PromotionTask t : tasks) {
                taskMap.put(t.getId(), t);
            }
        }
        result.setRecords(records.stream().map(a -> {
            PromotionAcceptVO vo = PromotionAcceptVO.from(a);
            PromotionTask t = taskMap.get(a.getTaskId());
            if (t != null) {
                vo.setTaskTitle(t.getTitle());
                vo.setPlatform(t.getPlatform());
                vo.setSettlementType(t.getSettlementType());
                vo.setPricePerUnit(t.getPricePerUnit());
            }
            return vo;
        }).collect(Collectors.toList()));
        return result;
    }

    /**
     * 结算计算
     *  - CPS: 固定分成 pricePerUnit * 数量(engagementCount 视为销售单数)
     *  - CPE: pricePerUnit * engagementCount
     *  - CPM: pricePerUnit * (engagementCount / 1000)
     */
    public BigDecimal calculateEarnings(PromotionTask task, int engagementCount) {
        if (task == null || task.getPricePerUnit() == null) {
            return BigDecimal.ZERO;
        }
        if (engagementCount < 0) {
            engagementCount = 0;
        }
        BigDecimal price = task.getPricePerUnit();
        String type = task.getSettlementType();
        if (SettlementType.CPS.equals(type)) {
            // 固定分成 * 数量
            return price.multiply(BigDecimal.valueOf(engagementCount));
        }
        if (SettlementType.CPE.equals(type)) {
            // 单价 * 互动量
            return price.multiply(BigDecimal.valueOf(engagementCount));
        }
        if (SettlementType.CPM.equals(type)) {
            // 单价 * (曝光量 / 1000)
            if (engagementCount == 0) {
                return BigDecimal.ZERO;
            }
            return price.multiply(BigDecimal.valueOf(engagementCount))
                    .divide(BigDecimal.valueOf(1000), 2, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelTask(Long taskId, Long userId) {
        PromotionTask task = requireTask(taskId);
        if (!task.getCreatorId().equals(userId)) {
            throw new BusinessException(403, "无权取消他人创建的任务");
        }
        if ("completed".equals(task.getStatus()) || "cancelled".equals(task.getStatus())) {
            throw new BusinessException(400, "任务已结束，无法取消");
        }
        Long activeCount = promotionAcceptMapper.selectCount(new LambdaQueryWrapper<PromotionAccept>()
                .eq(PromotionAccept::getTaskId, taskId)
                .in(PromotionAccept::getStatus, "submitted", "approved", "settled"));
        if (activeCount != null && activeCount > 0) {
            throw new BusinessException(400, "已有接取人提交内容，请先完成审核与结算后再取消");
        }
        // 未提交的接取记录统一关闭，并通知接取人
        List<PromotionAccept> pendingAccepts = promotionAcceptMapper.selectList(
                new LambdaQueryWrapper<PromotionAccept>()
                        .eq(PromotionAccept::getTaskId, taskId)
                        .eq(PromotionAccept::getStatus, "pending"));
        for (PromotionAccept accept : pendingAccepts) {
            promotionAcceptMapper.update(null, new LambdaUpdateWrapper<PromotionAccept>()
                    .eq(PromotionAccept::getId, accept.getId())
                    .set(PromotionAccept::getStatus, "cancelled"));
            notificationService.notifyWithBiz(accept.getUserId(), "task", "任务已取消",
                    "你接取的任务「" + task.getTitle() + "」已被发布方取消，无需再提交内容。",
                    "task", taskId);
        }
        promotionTaskMapper.update(null, new LambdaUpdateWrapper<PromotionTask>()
                .eq(PromotionTask::getId, taskId)
                .set(PromotionTask::getStatus, "cancelled"));
        // 退回剩余冻结预算
        int remaining = task.getFrozenPoints() == null ? 0 : task.getFrozenPoints();
        if (remaining > 0) {
            pointsService.recharge(task.getCreatorId(), remaining, "任务取消退回冻结预算", null, "task_market");
            promotionTaskMapper.update(null, new LambdaUpdateWrapper<PromotionTask>()
                    .eq(PromotionTask::getId, taskId)
                    .set(PromotionTask::getFrozenPoints, 0));
        }
        log.info("取消任务 taskId={}, userId={}, refundPoints={}", taskId, userId, remaining);
    }

    @Override
    public Page<PromotionAcceptVO> listTaskAccepts(Long taskId, Long userId, int page, int size) {
        PromotionTask task = requireTask(taskId);
        requireTaskOwner(task, userId);
        Page<PromotionAccept> modelPage = new Page<>(page <= 0 ? 1 : page, size <= 0 ? 10 : size);
        promotionAcceptMapper.selectPage(modelPage, new LambdaQueryWrapper<PromotionAccept>()
                .eq(PromotionAccept::getTaskId, taskId)
                .orderByDesc(PromotionAccept::getCreatedAt)
                .orderByDesc(PromotionAccept::getId));
        Page<PromotionAcceptVO> result = new Page<>(modelPage.getCurrent(), modelPage.getSize(), modelPage.getTotal());
        List<PromotionAccept> records = modelPage.getRecords();
        if (records.isEmpty()) {
            result.setRecords(List.of());
            return result;
        }
        // 批量查询接取人昵称
        List<Long> userIds = records.stream()
                .map(PromotionAccept::getUserId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        Map<Long, String> userNameMap = new HashMap<>();
        if (!userIds.isEmpty()) {
            List<SysUser> users = sysUserMapper.selectBatchIds(userIds);
            for (SysUser u : users) {
                userNameMap.put(u.getId(), u.getNickname() != null ? u.getNickname() : u.getUsername());
            }
        }
        result.setRecords(records.stream().map(a -> {
            PromotionAcceptVO vo = PromotionAcceptVO.from(a);
            vo.setUserName(userNameMap.get(a.getUserId()));
            vo.setTaskTitle(task.getTitle());
            vo.setPlatform(task.getPlatform());
            vo.setSettlementType(task.getSettlementType());
            vo.setPricePerUnit(task.getPricePerUnit());
            return vo;
        }).collect(Collectors.toList()));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveAccept(Long acceptId, Integer engagementCount, Long userId) {
        PromotionAccept accept = requireAccept(acceptId);
        PromotionTask task = requireTask(accept.getTaskId());
        requireTaskOwner(task, userId);
        if (!"submitted".equals(accept.getStatus())) {
            throw new BusinessException(400, "仅已提交的记录可审核通过，当前状态: " + accept.getStatus());
        }
        int count = engagementCount == null
                ? (accept.getEngagementCount() == null ? 0 : accept.getEngagementCount())
                : Math.max(engagementCount, 0);
        BigDecimal earnings = calculateEarnings(task, count);
        promotionAcceptMapper.update(null, new LambdaUpdateWrapper<PromotionAccept>()
                .eq(PromotionAccept::getId, acceptId)
                .set(PromotionAccept::getEngagementCount, count)
                .set(PromotionAccept::getEarnings, earnings)
                .set(PromotionAccept::getRejectReason, null)
                .set(PromotionAccept::getStatus, "approved"));
        log.info("审核通过接取记录 acceptId={}, userId={}, count={}, earnings={}", acceptId, userId, count, earnings);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectAccept(Long acceptId, String reason, Long userId) {
        if (!StringUtils.hasText(reason)) {
            throw new BusinessException(400, "驳回原因不能为空");
        }
        PromotionAccept accept = requireAccept(acceptId);
        PromotionTask task = requireTask(accept.getTaskId());
        requireTaskOwner(task, userId);
        if (!"submitted".equals(accept.getStatus())) {
            throw new BusinessException(400, "仅已提交的记录可驳回，当前状态: " + accept.getStatus());
        }
        String trimmed = reason.trim();
        if (trimmed.length() > 500) {
            trimmed = trimmed.substring(0, 500);
        }
        promotionAcceptMapper.update(null, new LambdaUpdateWrapper<PromotionAccept>()
                .eq(PromotionAccept::getId, acceptId)
                .set(PromotionAccept::getRejectReason, trimmed)
                .set(PromotionAccept::getStatus, "rejected"));
        log.info("驳回接取记录 acceptId={}, userId={}, reason={}", acceptId, userId, trimmed);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void settleAccept(Long acceptId, Long userId) {
        PromotionAccept accept = requireAccept(acceptId);
        PromotionTask task = requireTask(accept.getTaskId());
        requireTaskOwner(task, userId);
        if (!"approved".equals(accept.getStatus())) {
            throw new BusinessException(400, "仅已通过的记录可结算，当前状态: " + accept.getStatus());
        }
        BigDecimal earnings = accept.getEarnings() == null ? BigDecimal.ZERO : accept.getEarnings();
        // 收益不足 1 积分时按 0 积分结案，避免记录永久卡在“已通过、待结算”
        int points = Math.max(0, earnings.setScale(0, RoundingMode.HALF_UP).intValue());
        int frozen = task.getFrozenPoints() == null ? 0 : task.getFrozenPoints();
        if (points > frozen) {
            throw new BusinessException(400, "任务冻结预算不足，无法结算 " + points + " 积分");
        }
        // 幂等：只有仍处于 approved 的记录才能结算，重复点击不会重复发放
        int affected = promotionAcceptMapper.update(null, new LambdaUpdateWrapper<PromotionAccept>()
                .eq(PromotionAccept::getId, acceptId)
                .eq(PromotionAccept::getStatus, "approved")
                .set(PromotionAccept::getStatus, "settled")
                .set(PromotionAccept::getSettledAt, LocalDateTime.now()));
        if (affected == 0) {
            throw new BusinessException(400, "该记录已结算，请勿重复操作");
        }
        if (points > 0) {
            pointsService.recharge(accept.getUserId(), points, "任务结算收益", null, "task_market");
            // 原子扣减冻结预算并累加已结算积分，避免并发结算导致冻结预算被超发
            int taskAffected = promotionTaskMapper.update(null, new LambdaUpdateWrapper<PromotionTask>()
                    .eq(PromotionTask::getId, task.getId())
                    .ge(PromotionTask::getFrozenPoints, points)
                    .setSql("frozen_points = frozen_points - " + points
                            + ", settled_points = settled_points + " + points));
            if (taskAffected == 0) {
                throw new BusinessException(400, "任务冻结预算不足，无法结算 " + points + " 积分");
            }
        }
        notificationService.notifyWithBiz(accept.getUserId(), "task", "任务收益已结算",
                points > 0
                        ? "任务「" + task.getTitle() + "」结算完成，已发放 " + points + " 积分。"
                        : "任务「" + task.getTitle() + "」收益不足 1 积分，本次按 0 积分结案，冻结预算将随任务完成退回。",
                "task", task.getId());
        // 名额用尽且没有待处理记录时，任务自动完成并退回剩余预算
        int totalSlots = task.getTotalSlots() == null ? 0 : task.getTotalSlots();
        int accepted = task.getAcceptedCount() == null ? 0 : task.getAcceptedCount();
        Long pending = promotionAcceptMapper.selectCount(new LambdaQueryWrapper<PromotionAccept>()
                .eq(PromotionAccept::getTaskId, task.getId())
                .in(PromotionAccept::getStatus, "pending", "submitted", "approved"));
        if (accepted >= totalSlots && (pending == null || pending == 0)) {
            promotionTaskMapper.update(null, new LambdaUpdateWrapper<PromotionTask>()
                    .eq(PromotionTask::getId, task.getId())
                    .set(PromotionTask::getStatus, "completed"));
            // 重新读取冻结余额，避免并发结算后退回金额不准确
            PromotionTask latest = promotionTaskMapper.selectById(task.getId());
            int remaining = latest == null || latest.getFrozenPoints() == null ? 0 : latest.getFrozenPoints();
            if (remaining > 0) {
                pointsService.recharge(task.getCreatorId(), remaining, "任务完成退回剩余预算", null, "task_market");
                promotionTaskMapper.update(null, new LambdaUpdateWrapper<PromotionTask>()
                        .eq(PromotionTask::getId, task.getId())
                        .set(PromotionTask::getFrozenPoints, 0));
            }
        }
        log.info("结算接取记录 acceptId={}, userId={}, earnings={}, points={}, remainingFrozen={}",
                acceptId, userId, earnings, points, frozen - points);
    }

    // ---------------- 私有辅助 ----------------

    private PromotionAccept requireAccept(Long acceptId) {
        PromotionAccept accept = promotionAcceptMapper.selectById(acceptId);
        if (accept == null) {
            throw new BusinessException(404, "接取记录不存在");
        }
        return accept;
    }

    /** 状态码转中文，避免错误提示直接暴露 open/submitted 等内部值 */
    private String statusLabel(String status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case "open" -> "招募中";
            case "in_progress" -> "进行中";
            case "completed" -> "已完成";
            case "cancelled" -> "已取消";
            case "pending" -> "待提交";
            case "submitted" -> "待审核";
            case "approved" -> "已通过";
            case "rejected" -> "已驳回";
            case "settled" -> "已结算";
            default -> status;
        };
    }

    private void requireTaskOwner(PromotionTask task, Long userId) {
        if (!task.getCreatorId().equals(userId)) {
            throw new BusinessException(403, "无权操作他人创建的任务");
        }
    }

    private PromotionTask requireTask(Long taskId) {
        PromotionTask task = promotionTaskMapper.selectById(taskId);
        if (task == null) {
            throw new BusinessException(404, "任务不存在");
        }
        return task;
    }

    private Page<PromotionTaskVO> toTaskVOPage(Page<PromotionTask> modelPage) {
        Page<PromotionTaskVO> result = new Page<>(modelPage.getCurrent(), modelPage.getSize(), modelPage.getTotal());
        List<PromotionTask> records = modelPage.getRecords();
        if (records.isEmpty()) {
            result.setRecords(List.of());
            return result;
        }
        // 批量查询创建者昵称
        List<Long> creatorIds = records.stream()
                .map(PromotionTask::getCreatorId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        Map<Long, String> creatorNameMap = new HashMap<>();
        if (!creatorIds.isEmpty()) {
            List<SysUser> users = sysUserMapper.selectBatchIds(creatorIds);
            for (SysUser u : users) {
                creatorNameMap.put(u.getId(), u.getNickname() != null ? u.getNickname() : u.getUsername());
            }
        }
        result.setRecords(records.stream().map(t -> {
            PromotionTaskVO vo = PromotionTaskVO.from(t);
            vo.setCreatorName(creatorNameMap.get(t.getCreatorId()));
            return vo;
        }).collect(Collectors.toList()));
        return result;
    }
}
