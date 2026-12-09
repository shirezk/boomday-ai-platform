package com.marketing.generator.service;

import com.marketing.generator.dto.MembershipInfoVO;
import com.marketing.generator.dto.MembershipPlanVO;
import com.marketing.generator.dto.MembershipStatsVO;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.Membership;

import java.time.LocalDateTime;
import java.util.List;

public interface MembershipService {

    /** 获取用户当前会员信息(等级、到期、权益) */
    MembershipInfoVO getMembershipInfo(Long userId);

    /** 获取所有会员套餐列表 */
    List<MembershipPlanVO> getPlans();

    /** 创建会员升级订单（pending 状态，未支付） */
    CreditOrder createUpgradeOrder(Long userId, Long planId, String period);

    /** 支付会员订单（系统回调使用，调用方需自行保证订单可信） */
    CreditOrder payMembershipOrder(Long orderId);

    /**
     * 支付会员订单：标记已支付 + 更新用户会员等级与到期时间。
     * userId 不为空时校验订单归属，避免用户支付他人订单。
     */
    CreditOrder payMembershipOrder(Long orderId, Long userId);

    /** 升级会员: 创建订单 -> 模拟支付 -> 更新用户会员等级与到期（兼容旧流程，内部调 createUpgradeOrder + payMembershipOrder） */
    CreditOrder upgradeMembership(Long userId, Long planId, String period);

    /**
     * 管理端订单退款：会员订单回收当前会员权益，充值订单按原积分扣回余额。
     * 重复退款会返回当前订单状态，不再重复扣减。
     */
    CreditOrder refundOrder(Long orderId, String remark);

    /**
     * 管理员手动调整用户会员等级（不走订单流程，不产生支付记录）
     * @param userId 目标用户ID
     * @param targetLevel 目标等级（1=free / 2=pro / 3=enterprise）
     * @param expireAt 到期时间，null 时按月度续期（now + 1 month），降级到 free 时清空
     */
    void adjustMembershipLevel(Long userId, Integer targetLevel, LocalDateTime expireAt);

    /** 获取指定等级的权益配置 */
    Membership getBenefits(Integer level);

    /** 定时检查过期会员并降级为免费版 */
    void checkAndDowngrade();

    /** 会员统计(各等级用户数、收入统计) */
    MembershipStatsVO getStats();
}
