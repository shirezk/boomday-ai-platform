package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.Membership;
import com.marketing.generator.entity.MembershipCreditGrant;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.MembershipCreditGrantMapper;
import com.marketing.generator.mapper.MembershipMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.service.MembershipCreditGrantService;
import com.marketing.generator.service.PointsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 会员月度积分发放实现。
 * 通过 membership_credit_grant 唯一键保证同一用户同一月份只发放一次；
 * 积分流水写入 sys_points_log（type=recharge, module=monthly_grant）。
 */
@Slf4j
@Service
public class MembershipCreditGrantServiceImpl implements MembershipCreditGrantService {

    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final MembershipCreditGrantMapper grantMapper;
    private final MembershipMapper membershipMapper;
    private final SysUserMapper sysUserMapper;
    private final PointsService pointsService;

    public MembershipCreditGrantServiceImpl(MembershipCreditGrantMapper grantMapper,
                                            MembershipMapper membershipMapper,
                                            SysUserMapper sysUserMapper,
                                            PointsService pointsService) {
        this.grantMapper = grantMapper;
        this.membershipMapper = membershipMapper;
        this.sysUserMapper = sysUserMapper;
        this.pointsService = pointsService;
    }

    @Override
    public int grantForMonth(String month) {
        YearMonth yearMonth = parseMonth(month);
        String grantMonth = yearMonth.format(MONTH_FMT);
        Map<Integer, Integer> creditsByLevel = loadMonthlyCredits();

        List<SysUser> users = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .gt(SysUser::getMembershipLevel, 1)
                .and(w -> w.isNull(SysUser::getMembershipExpire)
                        .or().gt(SysUser::getMembershipExpire, LocalDateTime.now())));
        int granted = 0;
        for (SysUser user : users) {
            try {
                if (grantOne(user, grantMonth, creditsByLevel)) {
                    granted++;
                }
            } catch (Exception e) {
                log.warn("会员月度积分发放失败: userId={}, month={}, error={}", user.getId(), grantMonth, e.getMessage());
            }
        }
        if (granted > 0) {
            log.info("会员月度积分发放完成: month={}, 人数={}", grantMonth, granted);
        }
        return granted;
    }

    @Override
    public boolean grantForUser(Long userId) {
        if (userId == null) {
            return false;
        }
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            return false;
        }
        return grantOne(user, YearMonth.now().format(MONTH_FMT), loadMonthlyCredits());
    }

    @Override
    @Scheduled(cron = "0 5 1 * * ?")
    public int grantCurrentMonth() {
        return grantForMonth(YearMonth.now().format(MONTH_FMT));
    }

    /**
     * 发放单个用户：等级 > 1、会员有效、配置了月度积分、当月未发放。
     */
    private boolean grantOne(SysUser user, String grantMonth, Map<Integer, Integer> creditsByLevel) {
        Integer level = user.getMembershipLevel();
        if (level == null || level <= 1) {
            return false;
        }
        if (user.getMembershipExpire() != null && !user.getMembershipExpire().isAfter(LocalDateTime.now())) {
            return false;
        }
        int credits = creditsByLevel.getOrDefault(level, 0);
        if (credits <= 0) {
            return false;
        }
        Long exists = grantMapper.selectCount(new LambdaQueryWrapper<MembershipCreditGrant>()
                .eq(MembershipCreditGrant::getUserId, user.getId())
                .eq(MembershipCreditGrant::getGrantMonth, grantMonth));
        if (exists != null && exists > 0) {
            return false;
        }

        MembershipCreditGrant record = new MembershipCreditGrant();
        record.setUserId(user.getId());
        record.setMembershipLevel(level);
        record.setGrantMonth(grantMonth);
        record.setCredits(credits);
        record.setCreatedAt(LocalDateTime.now());
        try {
            grantMapper.insert(record);
        } catch (DuplicateKeyException e) {
            // 并发下已被其他线程发放
            return false;
        }
        try {
            pointsService.recharge(user.getId(), credits, "会员月度积分 " + grantMonth, null, "monthly_grant");
        } catch (Exception e) {
            // 积分发放失败时回滚发放记录，等待下次重试
            grantMapper.deleteById(record.getId());
            throw e;
        }
        log.info("会员月度积分发放: userId={}, level={}, month={}, credits={}",
                user.getId(), level, grantMonth, credits);
        return true;
    }

    /** level -> monthlyCredits（仅启用且额度大于 0 的等级） */
    private Map<Integer, Integer> loadMonthlyCredits() {
        List<Membership> plans = membershipMapper.selectList(new LambdaQueryWrapper<Membership>()
                .eq(Membership::getEnabled, 1));
        Map<Integer, Integer> map = new HashMap<>();
        for (Membership plan : plans) {
            if (plan.getLevel() != null && plan.getMonthlyCredits() != null && plan.getMonthlyCredits() > 0) {
                map.put(plan.getLevel(), plan.getMonthlyCredits());
            }
        }
        return map;
    }

    private YearMonth parseMonth(String month) {
        if (month == null || month.isBlank()) {
            return YearMonth.now();
        }
        try {
            return YearMonth.parse(month, MONTH_FMT);
        } catch (DateTimeParseException e) {
            throw new com.marketing.generator.common.BusinessException(400, "月份格式错误，应为 yyyy-MM");
        }
    }
}
