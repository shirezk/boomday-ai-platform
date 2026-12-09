package com.marketing.generator;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.UsageDailyVO;
import com.marketing.generator.dto.UsageSummaryVO;
import com.marketing.generator.entity.Workspace;
import com.marketing.generator.mapper.InvoiceInfoMapper;
import com.marketing.generator.mapper.PlanMapper;
import com.marketing.generator.mapper.SubscriptionMapper;
import com.marketing.generator.mapper.UsageDailyMapper;
import com.marketing.generator.mapper.WorkspaceMapper;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.WorkspaceService;
import com.marketing.generator.service.impl.BillingServiceImpl;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BillingServiceImplTest {

    @Mock
    private UsageDailyMapper usageDailyMapper;
    @Mock
    private PlanMapper planMapper;
    @Mock
    private SubscriptionMapper subscriptionMapper;
    @Mock
    private InvoiceInfoMapper invoiceInfoMapper;
    @Mock
    private WorkspaceMapper workspaceMapper;
    @Mock
    private WorkspaceService workspaceService;
    @Mock
    private NotificationService notificationService;

    private BillingServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BillingServiceImpl(usageDailyMapper, planMapper, subscriptionMapper,
                invoiceInfoMapper, workspaceMapper, workspaceService, new SimpleMeterRegistry(),
                notificationService);
    }

    @Test
    void aggregateUsesPointPrice() {
        LocalDate date = LocalDate.of(2026, 11, 18);

        service.aggregate(date);

        verify(usageDailyMapper).aggregatePoints(eq(date), eq(new BigDecimal("0.01")));
        verify(usageDailyMapper).aggregatePublish(date);
    }

    @Test
    void summaryComputesBudgetRatio() {
        UsageSummaryVO raw = new UsageSummaryVO();
        raw.setCalls(10L);
        raw.setPoints(100L);
        raw.setCost(new BigDecimal("1.00"));
        when(usageDailyMapper.selectSummary(eq(10L), any(), any())).thenReturn(raw);

        Workspace workspace = new Workspace();
        workspace.setId(1L);
        workspace.setPlan("pro");
        workspace.setMonthlyBudget(new BigDecimal("100"));
        when(workspaceService.ensureDefault(10L)).thenReturn(workspace);
        when(subscriptionMapper.selectOne(any())).thenReturn(null);
        when(usageDailyMapper.sumCostByWorkspace(eq(1L), any(), any())).thenReturn(new BigDecimal("50"));

        UsageSummaryVO summary = service.summary(10L, null, null);

        assertEquals("pro", summary.getPlanCode());
        assertEquals(0, summary.getBudgetUsageRatio().compareTo(new BigDecimal("0.5")));
        assertEquals(0, summary.getMonthCost().compareTo(new BigDecimal("50")));
    }

    @Test
    void exportCsvEscapesComma() {
        UsageDailyVO row = new UsageDailyVO();
        row.setUsageDate(LocalDate.of(2026, 11, 18));
        row.setFeature("image,video");
        row.setCalls(3);
        row.setPoints(30);
        row.setCost(new BigDecimal("0.30"));
        when(usageDailyMapper.selectByUser(eq(10L), any(), any())).thenReturn(List.of(row));

        String csv = service.exportCsv(10L, null, null);

        assertTrue(csv.startsWith("\uFEFF日期,功能,调用次数,消耗积分,成本(元)"));
        assertTrue(csv.contains("\"image,video\",3,30,0.30"));
    }

    @Test
    void adminUsagePageDelegatesToMapperWithWorkspaceFilter() {
        UsageDailyVO row = new UsageDailyVO();
        row.setWorkspaceId(5L);
        row.setFeature("generate");
        when(usageDailyMapper.countForAdmin(eq(5L), any(), any())).thenReturn(23L);
        when(usageDailyMapper.selectForAdminPage(eq(5L), any(), any(), eq(10L), eq(10L)))
                .thenReturn(List.of(row));

        Page<UsageDailyVO> result = service.adminUsage(5L, null, null, 2, 10);

        assertEquals(23L, result.getTotal());
        assertEquals(2L, result.getCurrent());
        assertEquals(10L, result.getSize());
        assertEquals(1, result.getRecords().size());
        assertEquals(5L, result.getRecords().get(0).getWorkspaceId());
        verify(usageDailyMapper).selectForAdminPage(eq(5L), any(), any(), eq(10L), eq(10L));
    }

    @Test
    void adminUsageClampsPaginationAndQueriesAll() {
        when(usageDailyMapper.countForAdmin(eq(null), any(), any())).thenReturn(0L);
        when(usageDailyMapper.selectForAdminPage(eq(null), any(), any(), eq(0L), eq(10L)))
                .thenReturn(List.of());

        Page<UsageDailyVO> result = service.adminUsage(null, null, null, 0, 0);

        assertTrue(result.getRecords().isEmpty());
        assertEquals(1L, result.getCurrent());
        assertEquals(10L, result.getSize());
        verify(usageDailyMapper).countForAdmin(eq(null), any(), any());
    }

    @Test
    void updateBudgetRejectsMissingWorkspace() {
        when(workspaceMapper.selectById(99L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateBudget(99L, new BigDecimal("100")));
        assertEquals(404, ex.getCode());
    }
}
