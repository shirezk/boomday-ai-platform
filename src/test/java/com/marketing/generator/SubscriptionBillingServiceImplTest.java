package com.marketing.generator;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.marketing.generator.common.BusinessException;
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
import com.marketing.generator.service.UserOrderService;
import com.marketing.generator.service.impl.SubscriptionBillingServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SubscriptionBillingServiceImplTest {

    @Mock
    private PlanMapper planMapper;
    @Mock
    private SubscriptionMapper subscriptionMapper;
    @Mock
    private CreditOrderMapper creditOrderMapper;
    @Mock
    private InvoiceRequestMapper invoiceRequestMapper;
    @Mock
    private WorkspaceMapper workspaceMapper;
    @Mock
    private WorkspaceMemberMapper workspaceMemberMapper;
    @Mock
    private PointsService pointsService;
    @Mock
    private UserOrderService userOrderService;

    private SubscriptionBillingServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        MybatisConfiguration cfg = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(cfg, "");
        assistant.setCurrentNamespace("test");
        TableInfoHelper.initTableInfo(assistant, CreditOrder.class);
        TableInfoHelper.initTableInfo(assistant, Subscription.class);
        TableInfoHelper.initTableInfo(assistant, Plan.class);
        TableInfoHelper.initTableInfo(assistant, Workspace.class);
        TableInfoHelper.initTableInfo(assistant, WorkspaceMember.class);
        TableInfoHelper.initTableInfo(assistant, InvoiceRequest.class);
    }

    @BeforeEach
    void setUp() {
        service = new SubscriptionBillingServiceImpl(planMapper, subscriptionMapper, creditOrderMapper,
                invoiceRequestMapper, workspaceMapper, workspaceMemberMapper, pointsService, userOrderService);
    }

    private Workspace workspace(Long id, Long ownerId, int seatLimit) {
        Workspace w = new Workspace();
        w.setId(id);
        w.setOwnerUserId(ownerId);
        w.setSeatLimit(seatLimit);
        w.setPlan("free");
        w.setStatus(1);
        return w;
    }

    private Plan plan(String code, String price, int points, int seatLimit) {
        Plan p = new Plan();
        p.setId(1L);
        p.setCode(code);
        p.setName("专业版");
        p.setMonthlyPrice(new BigDecimal(price));
        p.setIncludedPoints(points);
        p.setSeatLimit(seatLimit);
        p.setStatus(1);
        return p;
    }

    private Subscription subscription(Long workspaceId, String planCode, int seats, LocalDateTime end) {
        Subscription s = new Subscription();
        s.setId(9L);
        s.setWorkspaceId(workspaceId);
        s.setPlanCode(planCode);
        s.setSeats(seats);
        s.setStatus("active");
        s.setCurrentPeriodStart(LocalDateTime.now().minusMonths(1));
        s.setCurrentPeriodEnd(end);
        return s;
    }

    private SubscriptionOrderRequest req(String planCode, String type, Integer months, Integer seats) {
        SubscriptionOrderRequest r = new SubscriptionOrderRequest();
        r.setWorkspaceId(1L);
        r.setPlanCode(planCode);
        r.setOrderType(type);
        r.setMonths(months);
        r.setSeats(seats);
        return r;
    }

    @Test
    void createOrder_new_computesAmountAndCredits() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        when(planMapper.selectOne(any())).thenReturn(plan("pro", "99", 5000, 3));
        when(subscriptionMapper.selectOne(any())).thenReturn(null);

        CreditOrder order = service.createOrder(10L, req("pro", "subscribe", 2, 3));

        assertEquals("subscription", order.getPlanType());
        assertEquals("subscription_new", order.getOrderType());
        assertEquals(2, order.getPeriodMonths());
        assertEquals(3, order.getSeatCount());
        assertEquals(99 * 2 * 3, order.getAmount(), 0.001);
        assertEquals(10000, order.getCredits());
        assertEquals("pending", order.getStatus());
        assertEquals("pro", order.getTargetPlanCode());
        verify(creditOrderMapper).insert(order);
    }

    @Test
    void createOrder_planNotFound_throws404() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        when(planMapper.selectOne(any())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.createOrder(10L, req("pro", "subscribe", 1, 1)));
        assertEquals(404, ex.getCode());
    }

    @Test
    void createOrder_invalidType_throws400() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        when(planMapper.selectOne(any())).thenReturn(plan("pro", "99", 5000, 3));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.createOrder(10L, req("pro", "upgrade", 1, 1)));
        assertEquals(400, ex.getCode());
    }

    @Test
    void createOrder_renewWithoutSubscription_throws400() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        when(planMapper.selectOne(any())).thenReturn(plan("pro", "99", 5000, 3));
        when(subscriptionMapper.selectOne(any())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.createOrder(10L, req("pro", "renew", 1, null)));
        assertEquals(400, ex.getCode());
    }

    @Test
    void createOrder_seatsExceedPlanLimit_throws400() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        when(planMapper.selectOne(any())).thenReturn(plan("pro", "99", 5000, 3));
        when(subscriptionMapper.selectOne(any())).thenReturn(subscription(1L, "pro", 2, LocalDateTime.now().plusDays(10)));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.createOrder(10L, req("pro", "seats", 1, 2)));
        assertEquals(400, ex.getCode());
    }

    @Test
    void createOrder_monthsOutOfRange_throws400() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        when(planMapper.selectOne(any())).thenReturn(plan("pro", "99", 5000, 3));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.createOrder(10L, req("pro", "subscribe", 25, 1)));
        assertEquals(400, ex.getCode());
    }

    @Test
    void createOrder_byAdminMember_allowed() {
        Workspace w = workspace(1L, 10L, 1);
        w.setOwnerUserId(99L);
        when(workspaceMapper.selectById(1L)).thenReturn(w);
        WorkspaceMember m = new WorkspaceMember();
        m.setRole("admin");
        m.setStatus(1);
        when(workspaceMemberMapper.selectOne(any())).thenReturn(m);
        when(planMapper.selectOne(any())).thenReturn(plan("pro", "99", 5000, 3));
        when(subscriptionMapper.selectOne(any())).thenReturn(null);

        CreditOrder order = service.createOrder(11L, req("pro", "subscribe", 1, 1));

        assertEquals(11L, order.getUserId());
        assertNotNull(order.getOrderNo());
    }

    @Test
    void createOrder_byStranger_throws403() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        when(workspaceMemberMapper.selectOne(any())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.createOrder(11L, req("pro", "subscribe", 1, 1)));
        assertEquals(403, ex.getCode());
    }

    @Test
    void payOrder_new_createsSubscriptionAndUpdatesWorkspace() {
        CreditOrder order = new CreditOrder();
        order.setId(5L);
        order.setUserId(10L);
        order.setWorkspaceId(1L);
        order.setPlanType("subscription");
        order.setOrderType("subscription_new");
        order.setTargetPlanCode("pro");
        order.setPeriodMonths(2);
        order.setSeatCount(3);
        order.setCredits(10000);
        order.setStatus("pending");
        when(creditOrderMapper.selectById(5L)).thenReturn(order);
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        when(planMapper.selectOne(any())).thenReturn(plan("pro", "99", 5000, 3));
        when(subscriptionMapper.selectOne(any())).thenReturn(null);

        CreditOrder paid = service.payOrder(5L, 10L);

        assertEquals("paid", paid.getStatus());
        ArgumentCaptor<Subscription> subCaptor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionMapper).insert(subCaptor.capture());
        assertEquals("pro", subCaptor.getValue().getPlanCode());
        assertEquals(3, subCaptor.getValue().getSeats());
        assertTrue(subCaptor.getValue().getCurrentPeriodEnd().isAfter(LocalDateTime.now()));
        ArgumentCaptor<Workspace> wsCaptor = ArgumentCaptor.forClass(Workspace.class);
        verify(workspaceMapper).updateById(wsCaptor.capture());
        assertEquals("pro", wsCaptor.getValue().getPlan());
        assertEquals(3, wsCaptor.getValue().getSeatLimit());
        verify(pointsService).recharge(eq(10L), eq(10000), anyString(), eq(5L), eq("subscription"));
    }

    @Test
    void payOrder_renew_extendsFromCurrentEnd() {
        CreditOrder order = new CreditOrder();
        order.setId(5L);
        order.setUserId(10L);
        order.setWorkspaceId(1L);
        order.setPlanType("subscription");
        order.setOrderType("subscription_renew");
        order.setTargetPlanCode("pro");
        order.setPeriodMonths(1);
        order.setSeatCount(2);
        order.setCredits(5000);
        order.setStatus("pending");
        LocalDateTime currentEnd = LocalDateTime.now().plusDays(10);
        when(creditOrderMapper.selectById(5L)).thenReturn(order);
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 3));
        when(planMapper.selectOne(any())).thenReturn(plan("pro", "99", 5000, 3));
        when(subscriptionMapper.selectOne(any())).thenReturn(subscription(1L, "pro", 2, currentEnd));

        service.payOrder(5L, 10L);

        ArgumentCaptor<Subscription> captor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionMapper).updateById(captor.capture());
        assertEquals(currentEnd.plusMonths(1), captor.getValue().getCurrentPeriodEnd());
        verify(subscriptionMapper, never()).insert(any(Subscription.class));
    }

    @Test
    void payOrder_seats_addsSeatsToSubscriptionAndWorkspace() {
        CreditOrder order = new CreditOrder();
        order.setId(5L);
        order.setUserId(10L);
        order.setWorkspaceId(1L);
        order.setPlanType("subscription");
        order.setOrderType("subscription_seats");
        order.setTargetPlanCode("pro");
        order.setPeriodMonths(1);
        order.setSeatCount(1);
        order.setCredits(0);
        order.setStatus("pending");
        when(creditOrderMapper.selectById(5L)).thenReturn(order);
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 2));
        when(planMapper.selectOne(any())).thenReturn(plan("pro", "99", 5000, 3));
        when(subscriptionMapper.selectOne(any())).thenReturn(subscription(1L, "pro", 2, LocalDateTime.now().plusDays(10)));

        service.payOrder(5L, 10L);

        ArgumentCaptor<Subscription> subCaptor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionMapper).updateById(subCaptor.capture());
        assertEquals(3, subCaptor.getValue().getSeats());
        ArgumentCaptor<Workspace> wsCaptor = ArgumentCaptor.forClass(Workspace.class);
        verify(workspaceMapper).updateById(wsCaptor.capture());
        assertEquals(3, wsCaptor.getValue().getSeatLimit());
        verify(pointsService, never()).recharge(anyLong(), anyInt(), anyString(), anyLong(), anyString());
    }

    @Test
    void payOrder_stranger_throws403() {
        CreditOrder order = new CreditOrder();
        order.setId(5L);
        order.setUserId(10L);
        order.setWorkspaceId(1L);
        order.setPlanType("subscription");
        order.setStatus("pending");
        when(creditOrderMapper.selectById(5L)).thenReturn(order);
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        when(workspaceMemberMapper.selectOne(any())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.payOrder(5L, 11L));
        assertEquals(403, ex.getCode());
    }

    @Test
    void payOrder_notPending_throws400() {
        CreditOrder order = new CreditOrder();
        order.setId(5L);
        order.setUserId(10L);
        order.setWorkspaceId(1L);
        order.setPlanType("subscription");
        order.setStatus("paid");
        when(creditOrderMapper.selectById(5L)).thenReturn(order);
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.payOrder(5L, 10L));
        assertEquals(400, ex.getCode());
    }

    @Test
    void payOrder_nonSubscriptionOrder_throws400() {
        CreditOrder order = new CreditOrder();
        order.setId(5L);
        order.setUserId(10L);
        order.setPlanType("recharge");
        order.setStatus("pending");
        when(creditOrderMapper.selectById(5L)).thenReturn(order);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.payOrder(5L, 10L));
        assertEquals(400, ex.getCode());
    }

    @Test
    void listOrders_returnsSubscriptionOrders() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        when(creditOrderMapper.selectList(any())).thenReturn(List.of());

        assertEquals(0, service.listOrders(1L, 10L).size());
    }

    @Test
    void submitInvoice_persistsPendingRequest() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        CreditOrder order = new CreditOrder();
        order.setId(100L);
        order.setUserId(10L);
        order.setWorkspaceId(1L);
        order.setPlanType("subscription");
        order.setStatus("paid");
        order.setAmount(198.00);
        when(creditOrderMapper.selectById(100L)).thenReturn(order);
        InvoiceRequestDTO dto = new InvoiceRequestDTO();
        dto.setWorkspaceId(1L);
        dto.setOrderId(100L);
        dto.setTitle("某某科技有限公司");
        dto.setAmount(new BigDecimal("198.00"));

        InvoiceRequest request = service.submitInvoice(10L, dto);

        assertEquals("pending", request.getStatus());
        assertEquals("某某科技有限公司", request.getTitle());
        verify(invoiceRequestMapper).insert(request);
    }

    @Test
    void listPlans_returnsActivePlans() {
        when(planMapper.selectList(any())).thenReturn(List.of(plan("pro", "99", 5000, 3)));

        assertEquals(1, service.listPlans().size());
    }
}
