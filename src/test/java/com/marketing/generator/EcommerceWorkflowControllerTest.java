package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.controller.user.EcommerceWorkflowController;
import com.marketing.generator.service.EcommerceWorkflowService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EcommerceWorkflowControllerTest {

    @Mock
    private EcommerceWorkflowService workflowService;
    @Mock
    private PointsService pointsService;
    @Mock
    private FeaturePointsService featurePointsService;
    @Mock
    private MembershipBenefitService membershipBenefitService;
    @Mock
    private GenTaskService genTaskService;

    private EcommerceWorkflowController controller;

    @BeforeEach
    void setUp() {
        controller = new EcommerceWorkflowController(workflowService, pointsService, featurePointsService,
                membershipBenefitService, genTaskService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(1L, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Map<String, Object> detailPageBody() {
        Map<String, Object> body = new HashMap<>();
        body.put("images", List.of("data:image/jpeg;base64,abc"));
        body.put("sellingPoints", "测试商品卖点");
        body.put("modules", List.of(Map.of("type", "hero_main", "count", 1)));
        body.put("imageModelCode", "img-model");
        return body;
    }

    @Test
    void detailPageSubmitDeductsPointsAndReturnsTaskId() {
        when(featurePointsService.getCost("ecommerce:detail_page")).thenReturn(50);
        when(pointsService.getBalance(1L)).thenReturn(100);
        when(workflowService.submitDetailPage(eq(1L), any())).thenReturn(88L);

        Result<Map<String, Object>> result = controller.submitDetailPage(detailPageBody());

        assertEquals(200, result.getCode());
        assertEquals(88L, result.getData().get("taskId"));
        verify(membershipBenefitService).requireFeature(1L, "ecommerce:detail_page");
        verify(pointsService).deduct(1L, 50, 88L, "ecommerce:detail_page", "详情页生成", "ecommerce");
    }

    @Test
    void detailPageRejectsInsufficientPoints() {
        when(featurePointsService.getCost("ecommerce:detail_page")).thenReturn(50);
        when(pointsService.getBalance(1L)).thenReturn(10);

        assertThrows(BusinessException.class, () -> controller.submitDetailPage(detailPageBody()));
        verify(workflowService, never()).submitDetailPage(anyLong(), any());
    }

    @Test
    void aiWriteUsesLightweightCostCode() {
        Map<String, Object> body = new HashMap<>();
        body.put("images", List.of("data:image/jpeg;base64,abc"));
        body.put("featureCode", "ecommerce:detail_page");
        body.put("llmModelCode", "llm-model");
        when(featurePointsService.isFeatureEnabled("ecommerce:ai_write")).thenReturn(true);
        when(featurePointsService.getCost("ecommerce:ai_write")).thenReturn(2);
        when(pointsService.getBalance(1L)).thenReturn(100);
        when(workflowService.aiWriteSellingPoints(eq(1L), any())).thenReturn("卖点一\n卖点二");

        Result<String> result = controller.aiWriteSellingPoints(body);

        assertEquals("卖点一\n卖点二", result.getData());
        verify(membershipBenefitService).requireFeature(1L, "ecommerce:detail_page");
        verify(pointsService).deduct(eq(1L), eq(2), isNull(), eq("ecommerce:ai_write"),
                eq("AI帮写卖点"), eq("ecommerce"));
    }

    @Test
    void aiWriteRejectsUnknownFeatureCode() {
        Map<String, Object> body = new HashMap<>();
        body.put("images", List.of("data:image/jpeg;base64,abc"));
        body.put("featureCode", "ecommerce:unknown");
        body.put("llmModelCode", "llm-model");

        assertThrows(BusinessException.class, () -> controller.aiWriteSellingPoints(body));
        verify(workflowService, never()).aiWriteSellingPoints(anyLong(), any());
    }

    @Test
    void changeBgSubmitReturnsTaskId() {
        when(featurePointsService.getCost("ecommerce:change_bg")).thenReturn(10);
        when(pointsService.getBalance(1L)).thenReturn(100);
        when(workflowService.submitChangeBg(eq(1L), any())).thenReturn(66L);

        Map<String, Object> body = new HashMap<>();
        body.put("image", "data:image/jpeg;base64,abc");
        body.put("scene", "home");
        body.put("imageModelCode", "img-model");

        Result<Map<String, Object>> result = controller.submitChangeBg(body);

        assertEquals(66L, result.getData().get("taskId"));
        verify(pointsService).deduct(eq(1L), eq(10), eq(66L), eq("ecommerce:change_bg"),
                eq("商品换背景生成"), eq("ecommerce"));
    }
}
