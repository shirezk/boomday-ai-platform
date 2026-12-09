package com.marketing.generator;

import com.marketing.generator.mapper.ContentMetricDailyMapper;
import com.marketing.generator.mapper.LlmCallLogMapper;
import com.marketing.generator.mapper.UsageDailyMapper;
import com.marketing.generator.service.impl.DataRetentionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DataRetentionServiceImplTest {

    @Mock
    private LlmCallLogMapper llmCallLogMapper;
    @Mock
    private UsageDailyMapper usageDailyMapper;
    @Mock
    private ContentMetricDailyMapper contentMetricDailyMapper;

    private DataRetentionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DataRetentionServiceImpl(llmCallLogMapper, usageDailyMapper, contentMetricDailyMapper);
        ReflectionTestUtils.setField(service, "batchSize", 2);
        ReflectionTestUtils.setField(service, "maxIterations", 10);
        ReflectionTestUtils.setField(service, "llmCallLogDays", 90);
        ReflectionTestUtils.setField(service, "usageDailyDays", 365);
        ReflectionTestUtils.setField(service, "contentMetricDays", 365);
    }

    @Test
    void cleanupLlmCallLog_loopsUntilBatchNotFull() {
        when(llmCallLogMapper.deleteOlderThan(any(), anyInt())).thenReturn(2, 0);

        long total = service.cleanupLlmCallLog(LocalDateTime.now());

        assertEquals(2, total);
        verify(llmCallLogMapper, times(2)).deleteOlderThan(any(), anyInt());
    }

    @Test
    void cleanupLlmCallLog_nothingToDelete_callsOnce() {
        when(llmCallLogMapper.deleteOlderThan(any(), anyInt())).thenReturn(0);

        assertEquals(0, service.cleanupLlmCallLog(LocalDateTime.now()));
        verify(llmCallLogMapper, times(1)).deleteOlderThan(any(), anyInt());
    }

    @Test
    void cleanupLlmCallLog_stopsAtMaxIterations() {
        when(llmCallLogMapper.deleteOlderThan(any(), anyInt())).thenReturn(2);

        long total = service.cleanupLlmCallLog(LocalDateTime.now());

        assertEquals(20, total); // maxIterations=10 * batchSize=2
        verify(llmCallLogMapper, times(10)).deleteOlderThan(any(), anyInt());
    }

    @Test
    void cleanupLlmCallLog_usesRetentionCutoff() {
        when(llmCallLogMapper.deleteOlderThan(any(), anyInt())).thenReturn(0);
        LocalDateTime now = LocalDateTime.now();

        service.cleanupLlmCallLog(now);

        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(llmCallLogMapper).deleteOlderThan(captor.capture(), anyInt());
        LocalDateTime cutoff = captor.getValue();
        assertTrue(cutoff.isBefore(now.minusDays(89)));
        assertTrue(cutoff.isAfter(now.minusDays(91)));
    }

    @Test
    void cleanupUsageDaily_usesDateCutoff() {
        when(usageDailyMapper.deleteOlderThan(any(), anyInt())).thenReturn(0);
        LocalDate today = LocalDate.now();

        service.cleanupUsageDaily(today);

        ArgumentCaptor<LocalDate> captor = ArgumentCaptor.forClass(LocalDate.class);
        verify(usageDailyMapper).deleteOlderThan(captor.capture(), anyInt());
        assertEquals(today.minusDays(365), captor.getValue());
    }

    @Test
    void run_sumsAllTables() {
        when(llmCallLogMapper.deleteOlderThan(any(), anyInt())).thenReturn(3, 0);
        when(usageDailyMapper.deleteOlderThan(any(), anyInt())).thenReturn(1, 0);
        when(contentMetricDailyMapper.deleteOlderThan(any(), anyInt())).thenReturn(0);

        assertEquals(4, service.run());
    }
}
