package com.marketing.generator.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.OrderNoUtil;
import com.marketing.generator.dto.MembershipInfoVO;
import com.marketing.generator.dto.MembershipPlanVO;
import com.marketing.generator.dto.MembershipStatsVO;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.Membership;
import com.marketing.generator.entity.SysPointsLog;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.CreditOrderMapper;
import com.marketing.generator.mapper.MembershipMapper;
import com.marketing.generator.mapper.SysPointsLogMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.service.MembershipCreditGrantService;
import com.marketing.generator.service.MembershipService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.UserOrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
public class MembershipServiceImpl implements MembershipService {

    private final MembershipMapper membershipMapper;
    private final CreditOrderMapper creditOrderMapper;
    private final SysUserMapper sysUserMapper;
    private final SysPointsLogMapper sysPointsLogMapper;
    private final PointsService pointsService;
    private final UserOrderService userOrderService;
    private final MembershipCreditGrantService membershipCreditGrantService;

    public MembershipServiceImpl(MembershipMapper membershipMapper,
                                  CreditOrderMapper creditOrderMapper,
                                  SysUserMapper sysUserMapper,
                                  SysPointsLogMapper sysPointsLogMapper,
                                  PointsService pointsService,
                                  UserOrderService userOrderService,
                                  MembershipCreditGrantService membershipCreditGrantService) {
        this.membershipMapper = membershipMapper;
        this.creditOrderMapper = creditOrderMapper;
        this.sysUserMapper = sysUserMapper;
        this.sysPointsLogMapper = sysPointsLogMapper;
        this.pointsService = pointsService;
        this.userOrderService = userOrderService;
        this.membershipCreditGrantService = membershipCreditGrantService;
    }

    @Override
    public MembershipInfoVO getMembershipInfo(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        Integer level = user.getMembershipLevel() == null ? 1 : user.getMembershipLevel();
        Membership membership = membershipMapper.selectOne(new LambdaQueryWrapper<Membership>()
                .eq(Membership::getLevel, level)
                .last("LIMIT 1"));
        Integer balance = pointsService.getBalance(userId);
        MembershipInfoVO vo = MembershipInfoVO.of(user, membership, balance);
        if (membership != null) {
            vo.setFeatures(parseFeatures(membership.getFeatures()));
        }
        return vo;
    }

    @Override
    public List<MembershipPlanVO> getPlans() {
        List<Membership> list = membershipMapper.selectList(new LambdaQueryWrapper<Membership>()
                .eq(Membership::getEnabled, 1)
                .orderByAsc(Membership::getSortOrder));
        return list.stream().map(MembershipPlanVO::from).collect(Collectors.toList());
    }

    @Override
    public CreditOrder createUpgradeOrder(Long userId, Long planId, String period) {
        userOrderService.validateCanCreateOrder(userId);
        Membership plan = membershipMapper.selectById(planId);
        if (plan == null || (plan.getEnabled() != null && plan.getEnabled() == 0)) {
            throw new BusinessException(404, "会员套餐不存在或已下架");
        }
        if (plan.getLevel() != null && plan.getLevel() == 1) {
            throw new BusinessException(400, "免费版无需升级");
        }
        boolean yearly = "yearly".equalsIgnoreCase(period);
        if (!yearly && !"monthly".equalsIgnoreCase(period)) {
            throw new BusinessException(400, "订阅周期无效, 仅支持 monthly/yearly");
        }
        double amount = yearly ? plan.getPriceYearly() : plan.getPriceMonthly();

        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }

        LocalDateTime base = LocalDateTime.now();
        if (user.getMembershipExpire() != null && user.getMembershipExpire().isAfter(base)) {
            base = user.getMembershipExpire();
        }
        LocalDateTime expire = yearly ? base.plusYears(1) : base.plusMonths(1);

        CreditOrder order = new CreditOrder();
        order.setOrderNo(OrderNoUtil.generate());
        order.setUserId(userId);
        order.setPlanType("membership");
        order.setPlanId(plan.getId());
        order.setPlanName(plan.getName() + (yearly ? "(年付)" : "(月付)"));
        order.setCredits(0);
        order.setAmount(amount);
        order.setPayMethod("pending");
        order.setStatus("pending");
        order.setExpireAt(expire);
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        creditOrderMapper.insert(order);
        log.info("用户{}创建会员升级订单: orderNo={}, plan={}, amount={}", userId, order.getOrderNo(), order.getPlanName(), amount);
        return order;
    }

    @Override
    public CreditOrder payMembershipOrder(Long orderId) {
        return payMembershipOrder(orderId, null);
    }

    @Override
    public CreditOrder payMembershipOrder(Long orderId, Long userId) {
        if (userId != null) {
            // 支付前清理超时待支付订单，避免过期订单被支付
            userOrderService.cleanupExpiredPendingOrders(userId);
        }
        CreditOrder order = creditOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }
        if (userId != null && !userId.equals(order.getUserId())) {
            throw new BusinessException(403, "无权支付他人订单");
        }
        if (!"membership".equals(order.getPlanType())) {
            throw new BusinessException(400, "非会员订单，请使用积分充值支付接口");
        }
        if ("paid".equals(order.getStatus())) {
            throw new BusinessException(400, "订单已支付，请勿重复支付");
        }
        if ("cancelled".equals(order.getStatus()) || "refunded".equals(order.getStatus())) {
            throw new BusinessException(400, "订单已取消或已退款，无法支付");
        }

        Long planId = order.getPlanId();
        Membership plan = membershipMapper.selectById(planId);
        if (plan == null) {
            throw new BusinessException(404, "会员套餐不存在");
        }

        order.setStatus("paid");
        order.setPayMethod("simulated");
        order.setPaidAt(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        creditOrderMapper.updateById(order);

        UpdateWrapper<SysUser> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", order.getUserId())
                .set("membership_level", plan.getLevel())
                .set("membership_expire", order.getExpireAt());
        sysUserMapper.update(null, updateWrapper);

        log.info("用户{}支付会员订单成功: orderNo={}, 等级={}, 到期={}", order.getUserId(), order.getOrderNo(), plan.getLevel(), order.getExpireAt());
        // 支付成功后即时发放当月月度积分（幂等，失败不阻断支付流程）
        try {
            membershipCreditGrantService.grantForUser(order.getUserId());
        } catch (Exception e) {
            log.warn("会员支付后发放月度积分失败: userId={}, error={}", order.getUserId(), e.getMessage());
        }
        return order;
    }

    @Override
    public CreditOrder upgradeMembership(Long userId, Long planId, String period) {
        CreditOrder order = createUpgradeOrder(userId, planId, period);
        return payMembershipOrder(order.getId(), userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CreditOrder refundOrder(Long orderId, String remark) {
        CreditOrder order = creditOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }
        if ("refunded".equals(order.getStatus())) {
            return order;
        }
        if (!"paid".equals(order.getStatus())) {
            throw new BusinessException(400, "仅已支付订单可以退款");
        }
        SysUser user = sysUserMapper.selectById(order.getUserId());
        if (user == null) {
            throw new BusinessException(404, "订单用户不存在");
        }

        if ("membership".equals(order.getPlanType())) {
            Membership plan = order.getPlanId() == null ? null : membershipMapper.selectById(order.getPlanId());
            boolean currentMembership = plan != null
                    && plan.getLevel() != null
                    && plan.getLevel().equals(user.getMembershipLevel())
                    && order.getExpireAt() != null
                    && order.getExpireAt().equals(user.getMembershipExpire());
            if (!currentMembership) {
                throw new BusinessException(400, "该订单不是当前生效的会员，不能直接退款");
            }
            // 会员退款回收权益，回到免费版
            sysUserMapper.update(null, new UpdateWrapper<SysUser>()
                    .eq("id", order.getUserId())
                    .set("membership_level", 1)
                    .set("membership_expire", null));
        } else {
            int credits = order.getCredits() == null ? 0 : order.getCredits();
            if (credits > 0) {
                int affected = sysUserMapper.update(null, new UpdateWrapper<SysUser>()
                        .eq("id", order.getUserId())
                        .ge("points", credits)
                        .setSql("points = points - " + credits));
                if (affected == 0) {
                    throw new BusinessException(400, "用户余额不足，无法扣回充值积分");
                }
                SysUser latest = sysUserMapper.selectById(order.getUserId());
                SysPointsLog pointsLog = new SysPointsLog();
                pointsLog.setUserId(order.getUserId());
                pointsLog.setChangeAmount(-credits);
                pointsLog.setOriginalAmount(-credits);
                pointsLog.setDiscount(BigDecimal.ONE);
                pointsLog.setBalanceAfter(latest == null || latest.getPoints() == null ? 0 : latest.getPoints());
                pointsLog.setType("refund");
                pointsLog.setOrderId(order.getId());
                pointsLog.setModule("order_refund");
                pointsLog.setRemark(remark == null || remark.isBlank() ? "订单退款扣回积分" : remark);
                sysPointsLogMapper.insert(pointsLog);
            }
        }

        order.setStatus("refunded");
        order.setUpdateTime(LocalDateTime.now());
        creditOrderMapper.updateById(order);
        log.info("管理员退款订单: orderNo={}, planType={}, userId={}, remark={}",
                order.getOrderNo(), order.getPlanType(), order.getUserId(), remark);
        return order;
    }

    @Override
    public void adjustMembershipLevel(Long userId, Integer targetLevel, LocalDateTime expireAt) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        if (targetLevel == null || targetLevel < 1) {
            throw new BusinessException(400, "目标等级无效");
        }
        // 等级不再写死上限，必须存在于等级配置表中
        Long levelExists = membershipMapper.selectCount(new LambdaQueryWrapper<Membership>()
                .eq(Membership::getLevel, targetLevel));
        if (levelExists == null || levelExists == 0) {
            throw new BusinessException(400, "目标等级不存在，请先在会员等级配置中新增");
        }
        Integer oldLevel = user.getMembershipLevel() == null ? 1 : user.getMembershipLevel();

        // 计算到期时间
        LocalDateTime expire;
        if (targetLevel == 1) {
            // 降级到 free: 清空到期时间
            expire = null;
        } else if (expireAt != null) {
            expire = expireAt;
        } else {
            // 默认 now + 1 月
            expire = LocalDateTime.now().plusMonths(1);
        }

        // 更新用户会员等级与到期时间
        UpdateWrapper<SysUser> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", userId)
                .set("membership_level", targetLevel)
                .set("membership_expire", expire);
        sysUserMapper.update(null, updateWrapper);

        log.info("管理员调整用户{}会员等级: {} -> {}, 到期={}", userId, oldLevel, targetLevel, expire);
        // 新等级对应功能权限通过 membership_permission 表动态生效（UNION 查询），
        // 无需在调整时写入 sys_user_permission 手动授权表，避免权限固化导致降级时无法回收。
        log.info("用户{}新等级 {} 权限通过 membership_permission 动态生效", userId, targetLevel);
    }

    @Override
    public Membership getBenefits(Integer level) {
        if (level == null) {
            level = 1;
        }
        return membershipMapper.selectOne(new LambdaQueryWrapper<Membership>()
                .eq(Membership::getLevel, level)
                .last("LIMIT 1"));
    }

    @Override
    @Scheduled(cron = "0 0 1 * * ?")
    public void checkAndDowngrade() {
        LocalDateTime now = LocalDateTime.now();
        List<SysUser> expired = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .gt(SysUser::getMembershipLevel, 1)
                .isNotNull(SysUser::getMembershipExpire)
                .lt(SysUser::getMembershipExpire, now));
        if (expired.isEmpty()) {
            return;
        }
        for (SysUser user : expired) {
            UpdateWrapper<SysUser> updateWrapper = new UpdateWrapper<>();
            updateWrapper.eq("id", user.getId())
                    .set("membership_level", 1)
                    .set("membership_expire", null);
            sysUserMapper.update(null, updateWrapper);
            log.info("用户{}会员已过期, 自动降级为免费版", user.getId());
            // 降级后高等级专属权限通过 membership_permission 动态查询自动失效，
            // 无需从 sys_user_permission 手动授权表删除（手动授权保持不变）。
            log.info("用户{}高等级权限通过 membership_permission 动态查询自动失效", user.getId());
        }
    }

    @Override
    public MembershipStatsVO getStats() {
        MembershipStatsVO vo = new MembershipStatsVO();
        Map<Integer, Long> levelCounts = new LinkedHashMap<>();

        // 等级配置（用于初始化各等级计数并映射等级名称）
        List<Membership> plans = membershipMapper.selectList(new LambdaQueryWrapper<Membership>()
                .orderByAsc(Membership::getSortOrder));
        for (Membership plan : plans) {
            if (plan.getLevel() != null) {
                levelCounts.put(plan.getLevel(), 0L);
            }
        }
        if (!levelCounts.containsKey(1)) {
            levelCounts.put(1, 0L);
        }

        // 各会员等级用户数
        List<Map<String, Object>> levelRows = sysUserMapper.selectMaps(
                new QueryWrapper<SysUser>()
                        .select("membership_level", "count(*) as cnt")
                        .groupBy("membership_level"));
        for (Map<String, Object> row : levelRows) {
            Object lvl = row.get("membership_level");
            Object cnt = row.get("cnt");
            int level = lvl == null ? 1 : ((Number) lvl).intValue();
            long count = cnt == null ? 0L : ((Number) cnt).longValue();
            levelCounts.put(level, count);
        }
        vo.setLevelCounts(levelCounts);

        // 等级分布列表(用于图表)
        List<MembershipStatsVO.LevelStatItem> levelStats = new ArrayList<>();
        Map<Integer, String> levelNames = plans.stream()
                .collect(Collectors.toMap(Membership::getLevel, Membership::getName, (a, b) -> a));
        levelCounts.forEach((level, count) -> {
            MembershipStatsVO.LevelStatItem item = new MembershipStatsVO.LevelStatItem();
            item.setName(levelNames.getOrDefault(level, "等级" + level));
            item.setCount(count);
            levelStats.add(item);
        });
        vo.setLevelStats(levelStats);

        // 收入统计
        List<Map<String, Object>> revenueRows = creditOrderMapper.selectMaps(
                new QueryWrapper<CreditOrder>()
                        .select("plan_type", "IFNULL(SUM(amount),0) as total", "count(*) as cnt")
                        .eq("status", "paid")
                        .groupBy("plan_type"));
        double rechargeRevenue = 0.0;
        double membershipRevenue = 0.0;
        long paidCount = 0L;
        for (Map<String, Object> row : revenueRows) {
            String type = (String) row.get("plan_type");
            double total = row.get("total") == null ? 0.0 : ((Number) row.get("total")).doubleValue();
            long cnt = row.get("cnt") == null ? 0L : ((Number) row.get("cnt")).longValue();
            paidCount += cnt;
            if ("recharge".equals(type)) {
                rechargeRevenue = total;
            } else if ("membership".equals(type)) {
                membershipRevenue = total;
            }
        }
        vo.setRechargeRevenue(round2(rechargeRevenue));
        vo.setMembershipRevenue(round2(membershipRevenue));
        vo.setTotalRevenue(round2(rechargeRevenue + membershipRevenue));
        vo.setPaidOrderCount(paidCount);
        return vo;
    }

    private double round2(double v) {
        return BigDecimal.valueOf(v).setScale(2, java.math.RoundingMode.HALF_UP).doubleValue();
    }

    private List<String> parseFeatures(String features) {
        if (features == null || features.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return JSONUtil.parseArray(features).toList(String.class);
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }
}
