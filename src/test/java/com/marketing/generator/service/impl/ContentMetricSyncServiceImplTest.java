package com.marketing.generator.service.impl;

import com.marketing.generator.dto.PublishMetricCandidate;
import com.marketing.generator.dto.aitoearn.PublishResultVO;
import com.marketing.generator.entity.ContentMetricDaily;
import com.marketing.generator.integration.aitoearn.AitoEarnPublishService;
import com.marketing.generator.mapper.ContentMetricDailyMapper;
import com.marketing.generator.mapper.PublishRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContentMetricSyncServiceImplTest {

    @Mock
    private PublishRecordMapper publishRecordMapper;
    @Mock
    private ContentMetricDailyMapper metricMapper;
    @Mock
    private AitoEarnPublishService aitoEarnPublishService;
    @InjectMocks
    private ContentMetricSyncServiceImpl service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "platforms", "xiaohongshu");
        ReflectionTestUtils.setField(service, "batchSize", 200);
        ReflectionTestUtils.setField(service, "lookbackDays", 30);
    }

    private PublishMetricCandidate candidate(Long recordId, Long flowId, Long userId, Long workspaceId, String platform) {
        PublishMetricCandidate c = new PublishMetricCandidate();
        c.setRecordId(recordId);
        c.setFlowId(flowId);
        c.setUserId(userId);
        c.setWorkspaceId(workspaceId);
        c.setPlatform(platform);
        c.setAccountId(10L);
        return c;
    }

    private PublishResultVO result(String platform, boolean withMetrics) {
        PublishResultVO r = new PublishResultVO();
        r.setPlatform(platform);
        r.setStatus("success");
        if (withMetrics) {
            r.setImpressions(1000L);
            r.setLikes(50L);
            r.setSpend(new BigDecimal("12.50"));
            r.setRawJson("{\"views\":1000}");
        }
        return r;
    }

    @Test
    void syncOnce_upsertsMetricForMatchingPlatform() {
        PublishMetricCandidate c = candidate(1L, 100L, 9L, 7L, "xiaohongshu");
        when(publishRecordMapper.selectSyncCandidates(anyList(), any(), anyInt(), any())).thenReturn(List.of(c));
        when(aitoEarnPublishService.getFlowStatus(100L, 9L)).thenReturn(List.of(result("xiaohongshu", true)));
        when(metricMapper.upsertDaily(any())).thenReturn(1);

        int n = service.syncOnce();

        assertEquals(1, n);
        ArgumentCaptor<ContentMetricDaily> cap = ArgumentCaptor.forClass(ContentMetricDaily.class);
        verify(metricMapper).upsertDaily(cap.capture());
        ContentMetricDaily row = cap.getValue();
        assertEquals(1L, row.getPublishRecordId());
        assertEquals(100L, row.getFlowId());
        assertEquals(7L, row.getWorkspaceId());
        assertEquals("xiaohongshu", row.getPlatform());
        assertEquals(1000L, row.getImpressions());
        assertEquals(50L, row.getLikes());
        assertEquals(new BigDecimal("12.50"), row.getSpend());
        assertEquals("aitoearn_sync", row.getSource());
        assertNotNull(row.getSyncBatch());
        assertNotNull(row.getSyncedAt());
        assertNotNull(row.getMetricDate());
        assertNull(row.getComments());
    }

    @Test
    void syncOnce_skipsResultWithoutAnyMetric() {
        PublishMetricCandidate c = candidate(2L, 200L, 9L, 7L, "xiaohongshu");
        when(publishRecordMapper.selectSyncCandidates(anyList(), any(), anyInt(), any())).thenReturn(List.of(c));
        when(aitoEarnPublishService.getFlowStatus(200L, 9L)).thenReturn(List.of(result("xiaohongshu", false)));

        assertEquals(0, service.syncOnce());
        verify(metricMapper, never()).upsertDaily(any());
    }

    @Test
    void syncOnce_fallsBackToFirstMetricResultWhenPlatformMismatch() {
        PublishMetricCandidate c = candidate(3L, 300L, 9L, 7L, "xiaohongshu");
        when(publishRecordMapper.selectSyncCandidates(anyList(), any(), anyInt(), any())).thenReturn(List.of(c));
        when(aitoEarnPublishService.getFlowStatus(300L, 9L)).thenReturn(List.of(result("wechat", true)));

        assertEquals(1, service.syncOnce());
        verify(metricMapper, times(1)).upsertDaily(any());
    }

    @Test
    void syncOnce_singleCandidateFailureDoesNotAbortBatch() {
        PublishMetricCandidate ok = candidate(4L, 400L, 9L, 7L, "xiaohongshu");
        PublishMetricCandidate bad = candidate(5L, 500L, 9L, 7L, "xiaohongshu");
        when(publishRecordMapper.selectSyncCandidates(anyList(), any(), anyInt(), any())).thenReturn(List.of(ok, bad));
        when(aitoEarnPublishService.getFlowStatus(400L, 9L)).thenReturn(List.of(result("xiaohongshu", true)));
        when(aitoEarnPublishService.getFlowStatus(500L, 9L)).thenThrow(new RuntimeException("boom"));

        assertEquals(1, service.syncOnce());
        verify(metricMapper, times(1)).upsertDaily(any());
    }

    @Test
    void syncOnce_noCandidates_returnsZeroAndNeverWrites() {
        when(publishRecordMapper.selectSyncCandidates(anyList(), any(), anyInt(), any())).thenReturn(List.of());
        assertEquals(0, service.syncOnce());
        verifyNoInteractions(metricMapper);
    }

    @Test
    void syncOnce_emptyPlatforms_returnsZeroWithoutQuerying() {
        ReflectionTestUtils.setField(service, "platforms", "   ");
        assertEquals(0, service.syncOnce());
        verifyNoInteractions(publishRecordMapper);
        verifyNoInteractions(metricMapper);
    }

    @Test
    void syncOnce_usesCandidateUserIdForApiKeyResolution() {
        PublishMetricCandidate c = candidate(6L, 600L, 42L, 7L, "xiaohongshu");
        when(publishRecordMapper.selectSyncCandidates(anyList(), any(), anyInt(), any())).thenReturn(List.of(c));
        when(aitoEarnPublishService.getFlowStatus(anyLong(), anyLong())).thenReturn(List.of(result("xiaohongshu", true)));

        service.syncOnce();

        verify(aitoEarnPublishService).getFlowStatus(600L, 42L);
    }

    @Test
    void syncOnce_parsesMultiPlatformConfig() {
        ReflectionTestUtils.setField(service, "platforms", " xiaohongshu , douyin ");
        PublishMetricCandidate c = candidate(7L, 700L, 9L, 7L, "douyin");
        when(publishRecordMapper.selectSyncCandidates(anyList(), any(), anyInt(), any())).thenReturn(List.of(c));
        when(aitoEarnPublishService.getFlowStatus(700L, 9L)).thenReturn(List.of(result("douyin", true)));

        assertEquals(1, service.syncOnce());
        verify(publishRecordMapper).selectSyncCandidates(anyList(), any(), anyInt(), any());
    }
}
