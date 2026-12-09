package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.PointsEstimateDTO;
import com.marketing.generator.dto.PointsEstimateVO;
import com.marketing.generator.dto.PointsLogPageQuery;
import com.marketing.generator.dto.PointsLogVO;
import com.marketing.generator.entity.Membership;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.entity.SysPointsLog;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.MembershipMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.mapper.SysPointsLogMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.PointsService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class PointsServiceImpl implements PointsService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final SysPointsLogMapper sysPointsLogMapper;
    private final SysUserMapper sysUserMapper;
    private final SysLlmModelMapper sysLlmModelMapper;
    private final MembershipMapper membershipMapper;
    private final NotificationService notificationService;

    @Value("${app.points.low-balance-threshold:50}")
    private int lowBalanceThreshold;

    public PointsServiceImpl(SysPointsLogMapper sysPointsLogMapper, SysUserMapper sysUserMapper,
                             SysLlmModelMapper sysLlmModelMapper, MembershipMapper membershipMapper,
                             NotificationService notificationService) {
        this.sysPointsLogMapper = sysPointsLogMapper;
        this.sysUserMapper = sysUserMapper;
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.membershipMapper = membershipMapper;
        this.notificationService = notificationService;
    }

    @Override
    public void recharge(Long userId, int amount, String remark) {
        recharge(userId, amount, remark, null, "recharge");
    }

    @Override
    public void recharge(Long userId, int amount, String remark, Long orderId, String module) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        int newBalance = (user.getPoints() == null ? 0 : user.getPoints()) + amount;
        UpdateWrapper<SysUser> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", userId).set("points", newBalance);
        sysUserMapper.update(null, updateWrapper);

        SysPointsLog log = new SysPointsLog();
        log.setUserId(userId);
        log.setChangeAmount(amount);
        log.setBalanceAfter(newBalance);
        log.setType("recharge");
        log.setOrderId(orderId);
        log.setModule(module);
        log.setCreatedBy(SecurityUtil.currentUserId());
        log.setRemark(remark);
        sysPointsLogMapper.insert(log);
    }

    @Override
    public void deduct(Long userId, int amount, Long taskId, String llmModel, String remark) {
        deduct(userId, amount, taskId, llmModel, remark, "marketing");
    }

    @Override
    public void deduct(Long userId, int amount, Long taskId, String llmModel, String remark, String module) {
        deductWithActual(userId, amount, taskId, llmModel, remark, module);
    }

    @Override
    public int previewActualAmount(Long userId, int amount) {
        if (amount <= 0) {
            return 0;
        }
        BigDecimal discount = getMembershipDiscount(userId);
        int actual = BigDecimal.valueOf(amount).multiply(discount)
                .setScale(0, RoundingMode.HALF_UP).intValue();
        return Math.max(1, actual);
    }

    @Override
    public int deductWithActual(Long userId, int amount, Long taskId, String llmModel, String remark, String module) {
        // 读取用户会员折扣系数
        BigDecimal discount = getMembershipDiscount(userId);
        int actualAmount = BigDecimal.valueOf(amount).multiply(discount).setScale(0, RoundingMode.HALF_UP).intValue();
        if (actualAmount < 1) actualAmount = 1; // 最少扣 1 积分

        int affected = sysPointsLogMapper.deductPoints(userId, actualAmount);
        if (affected == 0) {
            throw new BusinessException(403, "积分不足");
        }
        SysUser user = sysUserMapper.selectById(userId);
        Integer balanceAfter = user == null ? 0 : (user.getPoints() == null ? 0 : user.getPoints());

        SysPointsLog log = new SysPointsLog();
        log.setUserId(userId);
        log.setOriginalAmount(amount);              // 原价
        log.setDiscount(discount);                  // 折扣系数
        log.setChangeAmount(-actualAmount);          // 实扣
        log.setBalanceAfter(balanceAfter);
        log.setType("consume");
        log.setRefTaskId(taskId);
        log.setRefLlmModel(llmModel);
        log.setModule(module);
        log.setCreatedBy(SecurityUtil.currentUserId());
        // 生成备注：有折扣时备注折扣信息，无折扣时用原备注
        if (discount.compareTo(BigDecimal.ONE) < 0) {
            String discountRemark = String.format("会员折扣 %.1f 折, 原价 %d, 实扣 %d",
                    discount.doubleValue() * 10, amount, actualAmount);
            log.setRemark(StringUtils.hasText(remark) ? remark + " | " + discountRemark : discountRemark);
        } else {
            log.setRemark(remark);
        }
        sysPointsLogMapper.insert(log);

        // 累计消耗积分（按实扣金额累计）
        UpdateWrapper<SysUser> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", userId)
                .setSql("total_credit_consumed = total_credit_consumed + " + actualAmount);
        sysUserMapper.update(null, updateWrapper);
        notifyLowBalanceIfNeeded(userId, balanceAfter + actualAmount, balanceAfter);
        return actualAmount;
    }

    @Override
    public void deductExact(Long userId, int amount, Long taskId, String remark, String module) {
        if (amount <= 0) {
            return;
        }
        int affected = sysPointsLogMapper.deductPoints(userId, amount);
        if (affected == 0) {
            throw new BusinessException(403, "积分不足");
        }
        SysUser user = sysUserMapper.selectById(userId);
        Integer balanceAfter = user == null ? 0 : (user.getPoints() == null ? 0 : user.getPoints());

        SysPointsLog log = new SysPointsLog();
        log.setUserId(userId);
        log.setOriginalAmount(amount);
        log.setDiscount(BigDecimal.ONE);
        log.setChangeAmount(-amount);
        log.setBalanceAfter(balanceAfter);
        log.setType("consume");
        log.setRefTaskId(taskId);
        log.setModule(module);
        log.setCreatedBy(SecurityUtil.currentUserId());
        log.setRemark(remark);
        sysPointsLogMapper.insert(log);
        notifyLowBalanceIfNeeded(userId, balanceAfter + amount, balanceAfter);
    }

    /**
     * 余额从阈值以上首次跌破阈值时提醒一次，避免每次扣费都重复打扰。
     */
    private void notifyLowBalanceIfNeeded(Long userId, int before, int after) {
        int threshold = lowBalanceThreshold <= 0 ? 50 : lowBalanceThreshold;
        if (userId == null || before < threshold || after >= threshold || after < 0) {
            return;
        }
        try {
            notificationService.notifyWithBiz(userId, "points", "积分余额不足",
                    "当前积分余额 " + after + "，低于 " + threshold + "。为避免影响任务执行，请及时充值。",
                    "points", null, true);
        } catch (Exception e) {
            // 通知失败不影响扣费主流程
        }
    }

    @Override
    public Integer getBalance(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            return 0;
        }
        return user.getPoints() == null ? 0 : user.getPoints();
    }

    @Override
    public Page<PointsLogVO> pageLog(PointsLogPageQuery query) {
        long current = query.getCurrent() == null ? 1L : query.getCurrent();
        long size = query.getSize() == null ? 10L : query.getSize();
        Page<SysPointsLog> page = new Page<>(current, size);
        LambdaQueryWrapper<SysPointsLog> wrapper = new LambdaQueryWrapper<>();
        if (query.getUserId() != null) {
            wrapper.eq(SysPointsLog::getUserId, query.getUserId());
        }
        if (StringUtils.hasText(query.getType())) {
            wrapper.eq(SysPointsLog::getType, query.getType());
        }
        if (StringUtils.hasText(query.getModule())) {
            wrapper.eq(SysPointsLog::getModule, query.getModule());
        }
        if (StringUtils.hasText(query.getStartDate())) {
            LocalDate start = LocalDate.parse(query.getStartDate(), DATE_FMT);
            wrapper.ge(SysPointsLog::getCreateTime, start.atStartOfDay());
        }
        if (StringUtils.hasText(query.getEndDate())) {
            LocalDate end = LocalDate.parse(query.getEndDate(), DATE_FMT);
            wrapper.lt(SysPointsLog::getCreateTime, end.plusDays(1).atStartOfDay());
        }
        wrapper.orderByDesc(SysPointsLog::getId);
        sysPointsLogMapper.selectPage(page, wrapper);
        Page<PointsLogVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream()
                .map(PointsLogVO::from)
                .collect(Collectors.toList()));
        return result;
    }

    @Override
    public PointsEstimateVO estimateCost(PointsEstimateDTO dto) {
        if (!StringUtils.hasText(dto.getLlmModelCode())) {
            throw new BusinessException(400, "模型编码不能为空");
        }
        SysLlmModel model = sysLlmModelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                .eq(SysLlmModel::getCode, dto.getLlmModelCode())
                .last("LIMIT 1"));
        if (model == null) {
            throw new BusinessException(404, "模型不存在: " + dto.getLlmModelCode());
        }
        int unitCost = model.getPointsCost() == null ? 0 : model.getPointsCost();

        Map<String, Integer> detail = new LinkedHashMap<>();
        int totalCost = 0;

        // 文本基础消耗(单次调用)
        int textCost = unitCost;
        if (dto.getTextLength() != null && dto.getTextLength() > 0) {
            // 按 1000 字符为一个计费单位向上取整
            int textUnits = (dto.getTextLength() + 999) / 1000;
            textCost = unitCost * Math.max(1, textUnits);
        }
        detail.put("text", textCost);
        totalCost += textCost;

        // 图片消耗
        if (dto.getImageCount() != null && dto.getImageCount() > 0) {
            int imageCost = unitCost * dto.getImageCount();
            detail.put("image", imageCost);
            totalCost += imageCost;
        }

        // 视频消耗(按分钟计费, 不足1分钟按1分钟算)
        if (dto.getVideoDurationSeconds() != null && dto.getVideoDurationSeconds() > 0) {
            int videoMinutes = (dto.getVideoDurationSeconds() + 59) / 60;
            int videoCost = unitCost * videoMinutes;
            detail.put("video", videoCost);
            totalCost += videoCost;
        }

        Long userId = SecurityUtil.currentUserId();
        Integer balance = getBalance(userId);
        boolean sufficient = balance != null && balance >= totalCost;

        return PointsEstimateVO.of(totalCost, detail, sufficient);
    }

    /** 读取用户会员折扣系数，默认 1.0（不打折） */
    private BigDecimal getMembershipDiscount(Long userId) {
        try {
            SysUser user = sysUserMapper.selectById(userId);
            if (user == null || user.getMembershipLevel() == null) return BigDecimal.ONE;
            // 通过 memberships 表查折扣（V22 已有 discount 字段）
            Membership membership = membershipMapper.selectOne(
                    new LambdaQueryWrapper<Membership>().eq(Membership::getLevel, user.getMembershipLevel()));
            if (membership == null || membership.getDiscount() == null) return BigDecimal.ONE;
            return BigDecimal.valueOf(membership.getDiscount());
        } catch (Exception e) {
            return BigDecimal.ONE; // 异常时默认不打折，避免影响核心扣分流程
        }
    }
}
