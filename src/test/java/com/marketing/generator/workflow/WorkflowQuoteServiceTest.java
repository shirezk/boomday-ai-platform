package com.marketing.generator.workflow;

import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorkflowQuoteServiceTest {

    private WorkflowQuoteService quoteService;

    @BeforeEach
    void setUp() {
        FeaturePointsService featurePointsService = mock(FeaturePointsService.class);
        PointsService pointsService = mock(PointsService.class);
        Map<String, Integer> costs = Map.of(
                "marketing:generate", 2,
                "image:generate", 10,
                "video:script", 2,
                "video:agent", 120,
                "voice_tts", 2,
                "video:compose", 25,
                "audit_text", 1,
                "marketing:publish", 3
        );
        when(featurePointsService.getCost(anyString()))
                .thenAnswer(invocation -> costs.getOrDefault(invocation.getArgument(0), 0));
        when(featurePointsService.isFeatureEnabled(anyString())).thenReturn(true);
        when(pointsService.previewActualAmount(anyLong(), anyInt()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(pointsService.getBalance(1L)).thenReturn(1000);
        WorkflowModelResolver modelResolver = mock(WorkflowModelResolver.class);
        when(modelResolver.available(anyString())).thenReturn(true);
        MembershipBenefitService membershipBenefitService = mock(MembershipBenefitService.class);
        when(membershipBenefitService.isFeatureAvailable(anyLong(), anyString())).thenReturn(true);
        quoteService = new WorkflowQuoteService(featurePointsService, pointsService, modelResolver,
                membershipBenefitService);
    }

    @Test
    void shouldQuoteXhsDefaultAs55() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("topic", "氨基酸洁面");
        input.put("imageCount", 4);
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("quality", "standard");
        options.put("optionalSteps", Map.of("audio", false, "publish", false));
        WorkflowDtos.QuoteVO quote = quoteService.quote(1L,
                WorkflowTemplates.xhsNotePack(), input, options);
        assertEquals(55, quote.getEstimatedPoints());
        assertTrue(quote.isSufficient());
    }

    @Test
    void shouldQuoteDouyinDefaultAs424() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("productName", "便携榨汁杯");
        input.put("duration", 30);
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("quality", "standard");
        options.put("optionalSteps", Map.of("voice", true, "compose", true, "publish", false));
        WorkflowDtos.QuoteVO quote = quoteService.quote(1L,
                WorkflowTemplates.douyinProductVideo(), input, options);
        assertEquals(424, quote.getEstimatedPoints());
    }

    @Test
    void shouldExcludeOptionalStepsWhenDisabled() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("productName", "便携榨汁杯");
        input.put("duration", 15);
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("quality", "standard");
        options.put("optionalSteps", Map.of("voice", false, "compose", false, "publish", false));
        WorkflowDtos.QuoteVO quote = quoteService.quote(1L,
                WorkflowTemplates.douyinProductVideo(), input, options);
        assertEquals(2 + 2 + 20 + 240 + 2 + 1, quote.getEstimatedPoints());
    }

    @Test
    void shouldWarnWhenModelUnavailable() {
        FeaturePointsService featurePointsService = mock(FeaturePointsService.class);
        PointsService pointsService = mock(PointsService.class);
        when(featurePointsService.getCost(anyString())).thenReturn(10);
        when(featurePointsService.isFeatureEnabled(anyString())).thenReturn(true);
        when(pointsService.previewActualAmount(anyLong(), anyInt()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(pointsService.getBalance(1L)).thenReturn(1000);
        WorkflowModelResolver modelResolver = mock(WorkflowModelResolver.class);
        when(modelResolver.available("image")).thenReturn(false);
        when(modelResolver.available("text")).thenReturn(true);
        MembershipBenefitService membershipBenefitService = mock(MembershipBenefitService.class);
        when(membershipBenefitService.isFeatureAvailable(anyLong(), anyString())).thenReturn(true);
        WorkflowQuoteService service = new WorkflowQuoteService(featurePointsService, pointsService,
                modelResolver, membershipBenefitService);

        WorkflowDtos.QuoteVO quote = service.quote(1L, WorkflowTemplates.xhsNotePack(),
                Map.of("imageCount", 4), Map.of("quality", "standard"));

        assertTrue(quote.getWarnings().stream()
                .anyMatch(w -> "MODEL_UNAVAILABLE".equals(w.getCode())));
        assertTrue(quote.getBreakdown().stream()
                .anyMatch(item -> "cover".equals(item.getStepKey()) && !item.isAvailable()));
    }

    @Test
    void shouldCloseOptionalStepWhenPermissionDenied() {
        FeaturePointsService featurePointsService = mock(FeaturePointsService.class);
        PointsService pointsService = mock(PointsService.class);
        when(featurePointsService.getCost(anyString())).thenReturn(2);
        when(featurePointsService.isFeatureEnabled(anyString())).thenReturn(true);
        when(pointsService.previewActualAmount(anyLong(), anyInt()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(pointsService.getBalance(1L)).thenReturn(1000);
        WorkflowModelResolver modelResolver = mock(WorkflowModelResolver.class);
        when(modelResolver.available(anyString())).thenReturn(true);
        MembershipBenefitService membershipBenefitService = mock(MembershipBenefitService.class);
        when(membershipBenefitService.isFeatureAvailable(anyLong(), anyString())).thenReturn(true);
        when(membershipBenefitService.isFeatureAvailable(anyLong(), eq("voice_tts"))).thenReturn(false);
        WorkflowQuoteService service = new WorkflowQuoteService(featurePointsService, pointsService,
                modelResolver, membershipBenefitService);

        WorkflowDtos.QuoteVO quote = service.quote(1L, WorkflowTemplates.xhsNotePack(),
                Map.of("imageCount", 4),
                Map.of("quality", "standard", "optionalSteps", Map.of("audio", true)));

        assertTrue(quote.getWarnings().stream()
                .anyMatch(w -> "PERMISSION_DENIED".equals(w.getCode())));
        assertTrue(quote.getBreakdown().stream()
                .anyMatch(item -> "audio".equals(item.getStepKey()) && !item.isEnabled()));
    }

    @Test
    void shouldWarnWhenBalanceIsNotEnough() {
        PointsService pointsService = mock(PointsService.class);
        FeaturePointsService featurePointsService = mock(FeaturePointsService.class);
        when(featurePointsService.getCost(anyString())).thenReturn(120);
        when(featurePointsService.isFeatureEnabled(anyString())).thenReturn(true);
        when(pointsService.previewActualAmount(anyLong(), anyInt()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        when(pointsService.getBalance(2L)).thenReturn(10);
        WorkflowModelResolver modelResolver = mock(WorkflowModelResolver.class);
        when(modelResolver.available(anyString())).thenReturn(true);
        MembershipBenefitService membershipBenefitService = mock(MembershipBenefitService.class);
        when(membershipBenefitService.isFeatureAvailable(anyLong(), anyString())).thenReturn(true);
        WorkflowQuoteService service = new WorkflowQuoteService(featurePointsService, pointsService,
                modelResolver, membershipBenefitService);
        WorkflowDtos.QuoteVO quote = service.quote(2L, WorkflowTemplates.xhsNotePack(),
                Map.of("imageCount", 4), Map.of("quality", "standard"));
        assertFalse(quote.isSufficient());
        assertTrue(quote.getWarnings().stream()
                .anyMatch(w -> "POINTS_INSUFFICIENT".equals(w.getCode())));
    }
}
