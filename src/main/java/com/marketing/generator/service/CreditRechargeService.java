package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.PointsLogVO;
import com.marketing.generator.dto.UsageStatsVO;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.CreditRechargePlan;

import java.util.List;

public interface CreditRechargeService {

    /** 获取积分充值套餐列表 */
    List<CreditRechargePlan> getRechargePlans();

    /** 创建充值订单 */
    CreditOrder createRechargeOrder(Long userId, Long planId);

    /** 模拟支付(直接标记为已支付，并增加积分) */
    CreditOrder payOrder(Long orderId);

    /** 用户订单列表 */
    Page<CreditOrder> getOrders(Long userId, int page, int size);

    /** 订单详情 */
    CreditOrder getOrderDetail(Long orderId);

    /** 账单导出(返回指定日期范围内的积分变动明细) */
    List<PointsLogVO> exportBill(Long userId, String startDate, String endDate);

    /** 用量统计(按模块统计消耗, 本月消耗, 累计消耗) */
    UsageStatsVO getUsageStats(Long userId);
}
