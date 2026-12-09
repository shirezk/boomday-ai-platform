package com.marketing.generator.service;

/**
 * 会员月度积分发放服务。
 * 每个自然月为有效期内的付费会员发放其等级配置的月度积分，按 userId + 月份幂等。
 */
public interface MembershipCreditGrantService {

    /** 按月发放（month 格式 yyyy-MM），返回本次实际发放人数 */
    int grantForMonth(String month);

    /** 为单个用户发放当月积分，已发放或不符合条件返回 false */
    boolean grantForUser(Long userId);

    /** 定时任务入口：发放当月积分 */
    int grantCurrentMonth();
}
