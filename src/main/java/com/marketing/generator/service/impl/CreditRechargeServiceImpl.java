package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.OrderNoUtil;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.PointsLogPageQuery;
import com.marketing.generator.dto.PointsLogVO;
import com.marketing.generator.dto.UsageStatsVO;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.CreditRechargePlan;
import com.marketing.generator.entity.SysPointsLog;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.CreditOrderMapper;
import com.marketing.generator.mapper.CreditRechargePlanMapper;
import com.marketing.generator.mapper.SysPointsLogMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.service.CreditRechargeService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.UserOrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class CreditRechargeServiceImpl implements CreditRechargeService {

    private static final Map<String, String> MODULE_NAMES = Map.of(
            "marketing", "营销生成",
            "chatbot", "智能客服",
            "data", "数据分析",
            "audit", "内容审核",
            "voice", "语音服务",
            "recharge", "积分充值",
            "admin", "管理员调整"
    );

    private final CreditRechargePlanMapper creditRechargePlanMapper;
    private final CreditOrderMapper creditOrderMapper;
    private final SysPointsLogMapper sysPointsLogMapper;
    private final SysUserMapper sysUserMapper;
    private final PointsService pointsService;
    private final UserOrderService userOrderService;

    public CreditRechargeServiceImpl(CreditRechargePlanMapper creditRechargePlanMapper,
                                      CreditOrderMapper creditOrderMapper,
                                      SysPointsLogMapper sysPointsLogMapper,
                                      SysUserMapper sysUserMapper,
                                      PointsService pointsService,
                                      UserOrderService userOrderService) {
        this.creditRechargePlanMapper = creditRechargePlanMapper;
        this.creditOrderMapper = creditOrderMapper;
        this.sysPointsLogMapper = sysPointsLogMapper;
        this.sysUserMapper = sysUserMapper;
        this.pointsService = pointsService;
        this.userOrderService = userOrderService;
    }

    @Override
    public List<CreditRechargePlan> getRechargePlans() {
        return creditRechargePlanMapper.selectList(new LambdaQueryWrapper<CreditRechargePlan>()
                .eq(CreditRechargePlan::getEnabled, 1)
                .orderByAsc(CreditRechargePlan::getSortOrder));
    }

    @Override
    public CreditOrder createRechargeOrder(Long userId, Long planId) {
        userOrderService.validateCanCreateOrder(userId);
        CreditRechargePlan plan = creditRechargePlanMapper.selectById(planId);
        if (plan == null || (plan.getEnabled() != null && plan.getEnabled() == 0)) {
            throw new BusinessException(404, "充值套餐不存在或已下架");
        }
        int credits = (plan.getCredits() == null ? 0 : plan.getCredits())
                + (plan.getBonus() == null ? 0 : plan.getBonus());

        CreditOrder order = new CreditOrder();
        order.setOrderNo(OrderNoUtil.generate());
        order.setUserId(userId);
        order.setPlanType("recharge");
        order.setPlanId(plan.getId());
        order.setPlanName(plan.getName());
        order.setCredits(credits);
        order.setAmount(plan.getPrice());
        order.setPayMethod("simulated");
        order.setStatus("pending");
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        creditOrderMapper.insert(order);
        log.info("创建充值订单: userId={}, orderId={}, credits={}", userId, order.getId(), credits);
        return order;
    }

    @Override
    public CreditOrder payOrder(Long orderId) {
        // 支付前先清理超时待支付订单，避免过期订单被支付
        userOrderService.cleanupExpiredPendingOrders(SecurityUtil.currentUserId());
        CreditOrder order = creditOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }
        if (!"pending".equals(order.getStatus())) {
            throw new BusinessException(400, "订单状态不允许支付: " + order.getStatus());
        }
        Long currentUserId = SecurityUtil.currentUserId();
        if (order.getUserId() == null || !order.getUserId().equals(currentUserId)) {
            throw new BusinessException(403, "无权操作该订单");
        }

        // 模拟支付: 直接标记为已支付
        order.setStatus("paid");
        order.setPaidAt(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        creditOrderMapper.updateById(order);

        // 增加积分 + 记录流水
        int credits = order.getCredits() == null ? 0 : order.getCredits();
        if (credits > 0) {
            pointsService.recharge(order.getUserId(), credits,
                    "充值订单: " + order.getOrderNo(), order.getId(), "recharge");
        }
        log.info("订单支付成功: orderId={}, credits={}", orderId, credits);
        return order;
    }

    @Override
    public Page<CreditOrder> getOrders(Long userId, int page, int size) {
        Page<CreditOrder> p = new Page<>(page, size);
        LambdaQueryWrapper<CreditOrder> wrapper = new LambdaQueryWrapper<CreditOrder>()
                .eq(CreditOrder::getUserId, userId)
                // 充值记录只返回积分充值订单，避免会员升级与空间订阅订单混入
                .eq(CreditOrder::getPlanType, "recharge")
                .orderByDesc(CreditOrder::getId);
        return creditOrderMapper.selectPage(p, wrapper);
    }

    @Override
    public CreditOrder getOrderDetail(Long orderId) {
        CreditOrder order = creditOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }
        return order;
    }

    @Override
    public List<PointsLogVO> exportBill(Long userId, String startDate, String endDate) {
        PointsLogPageQuery query = new PointsLogPageQuery();
        query.setUserId(userId);
        query.setStartDate(startDate);
        query.setEndDate(endDate);
        query.setCurrent(1L);
        query.setSize(10000L);
        Page<PointsLogVO> page = pointsService.pageLog(query);
        return page.getRecords();
    }

    @Override
    public UsageStatsVO getUsageStats(Long userId) {
        UsageStatsVO vo = new UsageStatsVO();
        SysUser user = sysUserMapper.selectById(userId);
        vo.setTotalConsumed(user != null && user.getTotalCreditConsumed() != null
                ? user.getTotalCreditConsumed() : 0);

        // 按模块统计消耗(consume 类型, change_amount 为负, 取绝对值求和)
        List<Map<String, Object>> rows = sysPointsLogMapper.selectMaps(
                new QueryWrapper<SysPointsLog>()
                        .select("IFNULL(module,'other') as module",
                                "SUM(ABS(change_amount)) as total")
                        .eq("user_id", userId)
                        .eq("type", "consume")
                        .groupBy("module"));
        // 计算 other 总占比阈值所需的总额
        int grandTotal = 0;
        for (Map<String, Object> row : rows) {
            int total = row.get("total") == null ? 0 : ((Number) row.get("total")).intValue();
            grandTotal += total;
        }

        List<UsageStatsVO.ModuleStat> stats = new ArrayList<>();
        int monthConsumed = 0;
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        for (Map<String, Object> row : rows) {
            String mod = row.get("module") == null ? "other" : String.valueOf(row.get("module"));
            int total = row.get("total") == null ? 0 : ((Number) row.get("total")).intValue();
            UsageStatsVO.ModuleStat stat = new UsageStatsVO.ModuleStat();
            stat.setModule(mod);
            stat.setName(MODULE_NAMES.getOrDefault(mod, mod));
            stat.setValue(total);

            // 当某模块占比超过 60% 时, 按 ref_llm_model 进一步细分, 提供二级分类列表
            if (grandTotal > 0 && ((double) total / grandTotal) > 0.6) {
                stat.setSubItems(buildSubItems(userId, mod));
            }
            stats.add(stat);
        }
        vo.setModuleStats(stats);

        // 本月消耗
        List<SysPointsLog> monthLogs = sysPointsLogMapper.selectList(new LambdaQueryWrapper<SysPointsLog>()
                .eq(SysPointsLog::getUserId, userId)
                .eq(SysPointsLog::getType, "consume")
                .ge(SysPointsLog::getCreateTime, monthStart));
        for (SysPointsLog log : monthLogs) {
            monthConsumed += log.getChangeAmount() == null ? 0 : Math.abs(log.getChangeAmount());
        }
        vo.setMonthConsumed(monthConsumed);
        return vo;
    }

    /**
     * 对指定模块(或 other)的消耗按 ref_llm_model 进一步细分, 用于占比过大的分类展开查看
     */
    private List<UsageStatsVO.SubStat> buildSubItems(Long userId, String module) {
        QueryWrapper<SysPointsLog> qw = new QueryWrapper<SysPointsLog>()
                .select("IFNULL(ref_llm_model,'unknown') as model",
                        "SUM(ABS(change_amount)) as total")
                .eq("user_id", userId)
                .eq("type", "consume");
        if ("other".equals(module)) {
            // other 对应数据库中 module 为 NULL 的记录
            qw.and(w -> w.isNull("module").or().eq("module", ""));
        } else {
            qw.eq("module", module);
        }
        qw.groupBy("ref_llm_model");
        List<Map<String, Object>> subRows = sysPointsLogMapper.selectMaps(qw);
        List<UsageStatsVO.SubStat> subItems = new ArrayList<>();
        for (Map<String, Object> r : subRows) {
            String key = r.get("model") == null ? "unknown" : String.valueOf(r.get("model"));
            int total = r.get("total") == null ? 0 : ((Number) r.get("total")).intValue();
            UsageStatsVO.SubStat sub = new UsageStatsVO.SubStat();
            sub.setKey(key);
            sub.setName(key);
            sub.setValue(total);
            subItems.add(sub);
        }
        return subItems;
    }
}
