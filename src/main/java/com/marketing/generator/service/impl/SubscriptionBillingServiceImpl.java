package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.OrderNoUtil;
import com.marketing.generator.dto.InvoiceRequestDTO;
import com.marketing.generator.dto.SubscriptionOrderRequest;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.InvoiceRequest;
import com.marketing.generator.entity.Plan;
import com.marketing.generator.entity.Subscription;
import com.marketing.generator.entity.Workspace;
import com.marketing.generator.entity.WorkspaceMember;
import com.marketing.generator.mapper.CreditOrderMapper;
import com.marketing.generator.mapper.InvoiceRequestMapper;
import com.marketing.generator.mapper.PlanMapper;
import com.marketing.generator.mapper.SubscriptionMapper;
import com.marketing.generator.mapper.WorkspaceMapper;
import com.marketing.generator.mapper.WorkspaceMemberMapper;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.SubscriptionBillingService;
import com.marketing.generator.service.UserOrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class SubscriptionBillingServiceImpl implements SubscriptionBillingService {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionBillingServiceImpl.class);

    private static final String TYPE_NEW = "subscription_new";
    private static final String TYPE_RENEW = "subscription_renew";
    private static final String TYPE_SEATS = "subscription_seats";

    private final PlanMapper planMapper;
    private final SubscriptionMapper subscriptionMapper;
    private final CreditOrderMapper creditOrderMapper;
    private final InvoiceRequestMapper invoiceRequestMapper;
    private final WorkspaceMapper workspaceMapper;
    private final WorkspaceMemberMapper workspaceMemberMapper;
    private final PointsService pointsService;
    private final UserOrderService userOrderService;

    public SubscriptionBillingServiceImpl(PlanMapper planMapper,
                                          SubscriptionMapper subscriptionMapper,
                                          CreditOrderMapper creditOrderMapper,
                                          InvoiceRequestMapper invoiceRequestMapper,
                                          WorkspaceMapper workspaceMapper,
                                          WorkspaceMemberMapper workspaceMemberMapper,
                                          PointsService pointsService,
                                          UserOrderService userOrderService) {
        this.planMapper = planMapper;
        this.subscriptionMapper = subscriptionMapper;
        this.creditOrderMapper = creditOrderMapper;
        this.invoiceRequestMapper = invoiceRequestMapper;
        this.workspaceMapper = workspaceMapper;
        this.workspaceMemberMapper = workspaceMemberMapper;
        this.pointsService = pointsService;
        this.userOrderService = userOrderService;
    }

    @Override
    public List<Plan> listPlans() {
        return planMapper.selectList(new LambdaQueryWrapper<Plan>()
                .eq(Plan::getStatus, 1)
                .orderByAsc(Plan::getMonthlyPrice));
    }

    @Override
    public Subscription current(Long workspaceId, Long userId) {
        requireWorkspaceAccess(workspaceId, userId);
        return findSubscription(workspaceId);
    }

    @Override
    public CreditOrder createOrder(Long userId, SubscriptionOrderRequest request) {
        // 统一下单校验前清理超过 24 小时的待支付订单，避免过期单阻塞新购
        userOrderService.validateCanCreateOrder(userId);
        Workspace workspace = requireWorkspaceAccess(request.getWorkspaceId(), userId);
        Plan plan = findPlan(request.getPlanCode());
        int months = normalizeMonths(request.getMonths());
        int seats = normalizeSeats(request.getSeats());
        String orderType = resolveOrderType(request.getOrderType());
        Subscription current = findSubscription(workspace.getId());

        if ((TYPE_RENEW.equals(orderType) || TYPE_SEATS.equals(orderType))
                && (current == null || !plan.getCode().equals(current.getPlanCode()))) {
            throw new BusinessException(400, "当前空间没有该套餐的有效订阅，请先新购");
        }
        int planSeatLimit = plan.getSeatLimit() == null ? 1 : plan.getSeatLimit();
        if (TYPE_NEW.equals(orderType) && seats > planSeatLimit) {
            throw new BusinessException(400, "该套餐最多支持 " + planSeatLimit + " 个席位");
        }
        if (TYPE_SEATS.equals(orderType)) {
            int existing = current.getSeats() == null ? 0 : current.getSeats();
            if (existing + seats > planSeatLimit) {
                throw new BusinessException(400, "席位增购后超出套餐上限 " + planSeatLimit);
            }
        }

        int billedSeats;
        if (TYPE_RENEW.equals(orderType)) {
            billedSeats = current.getSeats() == null ? 1 : current.getSeats();
        } else {
            billedSeats = seats;
        }
        BigDecimal monthlyPrice = plan.getMonthlyPrice() == null ? BigDecimal.ZERO : plan.getMonthlyPrice();
        double amount = monthlyPrice.multiply(BigDecimal.valueOf((long) months * billedSeats)).doubleValue();
        int credits = TYPE_SEATS.equals(orderType) ? 0
                : (plan.getIncludedPoints() == null ? 0 : plan.getIncludedPoints()) * months;

        CreditOrder order = new CreditOrder();
        order.setOrderNo(OrderNoUtil.generate());
        order.setUserId(userId);
        order.setWorkspaceId(workspace.getId());
        order.setSeatCount(TYPE_RENEW.equals(orderType) ? billedSeats : seats);
        order.setPlanType("subscription");
        order.setOrderType(orderType);
        order.setPlanId(plan.getId());
        order.setPlanName(plan.getName());
        order.setTargetPlanCode(plan.getCode());
        order.setPeriodMonths(months);
        order.setCredits(credits);
        order.setAmount(amount);
        order.setPayMethod("simulated");
        order.setStatus("pending");
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        creditOrderMapper.insert(order);
        log.info("[B6] 创建订阅订单: userId={}, workspaceId={}, type={}, orderId={}",
                userId, workspace.getId(), orderType, order.getId());
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CreditOrder payOrder(Long orderId, Long userId) {
        // 支付前统一清理超时待支付订单，过期订单将被置为已取消
        userOrderService.cleanupExpiredPendingOrders(userId);
        CreditOrder order = creditOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }
        if (!"subscription".equals(order.getPlanType())) {
            throw new BusinessException(400, "非订阅订单，请使用原有支付流程");
        }
        Workspace workspace = requireWorkspaceAccess(order.getWorkspaceId(), userId);
        if (!userId.equals(order.getUserId()) && !workspace.getOwnerUserId().equals(userId)) {
            throw new BusinessException(403, "无权操作该订单");
        }
        if (!"pending".equals(order.getStatus())) {
            throw new BusinessException(400, "订单状态不允许支付: " + order.getStatus());
        }
        Plan plan = findPlan(order.getTargetPlanCode());
        int months = order.getPeriodMonths() == null ? 1 : order.getPeriodMonths();
        int seats = order.getSeatCount() == null ? 1 : order.getSeatCount();
        LocalDateTime now = LocalDateTime.now();

        Subscription subscription = findSubscription(workspace.getId());
        if (TYPE_RENEW.equals(order.getOrderType())) {
            LocalDateTime base = subscription.getCurrentPeriodEnd() != null
                    && subscription.getCurrentPeriodEnd().isAfter(now)
                    ? subscription.getCurrentPeriodEnd() : now;
            Subscription update = new Subscription();
            update.setId(subscription.getId());
            update.setStatus("active");
            update.setCurrentPeriodEnd(base.plusMonths(months));
            subscriptionMapper.updateById(update);
        } else if (TYPE_SEATS.equals(order.getOrderType())) {
            Subscription update = new Subscription();
            update.setId(subscription.getId());
            update.setSeats((subscription.getSeats() == null ? 0 : subscription.getSeats()) + seats);
            subscriptionMapper.updateById(update);
            Workspace wsUpdate = new Workspace();
            wsUpdate.setId(workspace.getId());
            wsUpdate.setSeatLimit((workspace.getSeatLimit() == null ? 1 : workspace.getSeatLimit()) + seats);
            workspaceMapper.updateById(wsUpdate);
        } else {
            if (subscription == null) {
                subscription = new Subscription();
                subscription.setWorkspaceId(workspace.getId());
                subscription.setPlanCode(plan.getCode());
                subscription.setSeats(seats);
                subscription.setStatus("active");
                subscription.setCurrentPeriodStart(now);
                subscription.setCurrentPeriodEnd(now.plusMonths(months));
                subscriptionMapper.insert(subscription);
            } else {
                Subscription update = new Subscription();
                update.setId(subscription.getId());
                update.setPlanCode(plan.getCode());
                update.setSeats(seats);
                update.setStatus("active");
                update.setCurrentPeriodStart(now);
                update.setCurrentPeriodEnd(now.plusMonths(months));
                subscriptionMapper.updateById(update);
            }
            Workspace wsUpdate = new Workspace();
            wsUpdate.setId(workspace.getId());
            wsUpdate.setPlan(plan.getCode());
            wsUpdate.setSeatLimit(plan.getSeatLimit() == null ? seats : plan.getSeatLimit());
            workspaceMapper.updateById(wsUpdate);
        }

        order.setStatus("paid");
        order.setPaidAt(now);
        order.setUpdateTime(now);
        creditOrderMapper.updateById(order);

        int credits = order.getCredits() == null ? 0 : order.getCredits();
        if (credits > 0) {
            pointsService.recharge(order.getUserId(), credits,
                    "订阅订单: " + order.getOrderNo(), order.getId(), "subscription");
        }
        log.info("[B6] 订阅订单支付成功: orderId={}, type={}, credits={}", orderId, order.getOrderType(), credits);
        return order;
    }

    @Override
    public List<CreditOrder> listOrders(Long workspaceId, Long userId) {
        requireWorkspaceAccess(workspaceId, userId);
        return creditOrderMapper.selectList(new LambdaQueryWrapper<CreditOrder>()
                .eq(CreditOrder::getWorkspaceId, workspaceId)
                .eq(CreditOrder::getPlanType, "subscription")
                .orderByDesc(CreditOrder::getId));
    }

    @Override
    public InvoiceRequest submitInvoice(Long userId, InvoiceRequestDTO dto) {
        requireWorkspaceAccess(dto.getWorkspaceId(), userId);
        // 统一改为按已支付订单开票：订单必填，金额必须与订单金额一致
        if (dto.getOrderId() == null) {
            throw new BusinessException(400, "请选择要开票的已支付订单");
        }
        CreditOrder order = creditOrderMapper.selectById(dto.getOrderId());
        if (order == null) {
            throw new BusinessException(404, "关联订单不存在");
        }
        if (!"paid".equals(order.getStatus())) {
            throw new BusinessException(400, "仅已支付订单可申请发票");
        }
        if ("subscription".equals(order.getPlanType())) {
            if (!dto.getWorkspaceId().equals(order.getWorkspaceId())) {
                throw new BusinessException(403, "无权为该订单申请发票");
            }
        } else if ("recharge".equals(order.getPlanType())) {
            // 充值订单无工作空间归属，按订单所有者校验
            if (order.getUserId() == null || !order.getUserId().equals(userId)) {
                throw new BusinessException(403, "无权为该订单申请发票");
            }
        } else {
            throw new BusinessException(400, "仅订阅或积分充值订单可申请发票");
        }
        if (order.getAmount() == null || order.getAmount() <= 0) {
            throw new BusinessException(400, "订单金额异常，无法开票");
        }
        BigDecimal orderAmount = BigDecimal.valueOf(order.getAmount());
        if (dto.getAmount() == null || dto.getAmount().compareTo(orderAmount) != 0) {
            throw new BusinessException(400, "开票金额必须等于订单金额");
        }
        InvoiceRequest request = new InvoiceRequest();
        request.setWorkspaceId(dto.getWorkspaceId());
        request.setUserId(userId);
        request.setOrderId(dto.getOrderId());
        request.setTitle(dto.getTitle());
        request.setTaxNo(dto.getTaxNo());
        request.setAmount(orderAmount);
        request.setEmail(dto.getEmail());
        request.setNote(dto.getNote());
        request.setStatus("pending");
        invoiceRequestMapper.insert(request);
        return request;
    }

    @Override
    public List<InvoiceRequest> listInvoices(Long workspaceId, Long userId) {
        requireWorkspaceAccess(workspaceId, userId);
        return invoiceRequestMapper.selectList(new LambdaQueryWrapper<InvoiceRequest>()
                .eq(InvoiceRequest::getWorkspaceId, workspaceId)
                .orderByDesc(InvoiceRequest::getId));
    }

    private Plan findPlan(String planCode) {
        Plan plan = planMapper.selectOne(new LambdaQueryWrapper<Plan>()
                .eq(Plan::getCode, planCode)
                .eq(Plan::getStatus, 1)
                .last("LIMIT 1"));
        if (plan == null) {
            throw new BusinessException(404, "套餐不存在或已下架");
        }
        return plan;
    }

    private Subscription findSubscription(Long workspaceId) {
        return subscriptionMapper.selectOne(new LambdaQueryWrapper<Subscription>()
                .eq(Subscription::getWorkspaceId, workspaceId)
                .last("LIMIT 1"));
    }

    private Workspace requireWorkspaceAccess(Long workspaceId, Long userId) {
        if (workspaceId == null) {
            throw new BusinessException(400, "工作空间ID不能为空");
        }
        Workspace workspace = workspaceMapper.selectById(workspaceId);
        if (workspace == null) {
            throw new BusinessException(404, "工作空间不存在");
        }
        if (workspace.getOwnerUserId() != null && workspace.getOwnerUserId().equals(userId)) {
            return workspace;
        }
        WorkspaceMember member = workspaceMemberMapper.selectOne(new LambdaQueryWrapper<WorkspaceMember>()
                .eq(WorkspaceMember::getWorkspaceId, workspaceId)
                .eq(WorkspaceMember::getUserId, userId)
                .last("LIMIT 1"));
        if (member == null || !("owner".equals(member.getRole()) || "admin".equals(member.getRole()))) {
            throw new BusinessException(403, "仅空间所有者或管理员可操作订阅");
        }
        return workspace;
    }

    private String resolveOrderType(String raw) {
        String type = raw == null ? "" : raw.trim().toLowerCase();
        switch (type) {
            case "subscribe":
            case "new":
                return TYPE_NEW;
            case "renew":
                return TYPE_RENEW;
            case "seats":
                return TYPE_SEATS;
            default:
                throw new BusinessException(400, "订单类型仅支持 subscribe/renew/seats");
        }
    }

    private int normalizeMonths(Integer months) {
        int value = months == null ? 1 : months;
        if (value < 1 || value > 24) {
            throw new BusinessException(400, "订阅周期需在 1-24 个月之间");
        }
        return value;
    }

    private int normalizeSeats(Integer seats) {
        int value = seats == null ? 1 : seats;
        if (value < 1 || value > 100) {
            throw new BusinessException(400, "席位数需在 1-100 之间");
        }
        return value;
    }
}
