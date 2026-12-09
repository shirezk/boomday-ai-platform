package com.marketing.generator;

import com.marketing.generator.scheduler.DeadLetterAlertScheduler;
import com.marketing.generator.service.AlertDeliveryService;
import com.marketing.generator.service.QueueMonitorService;
import com.marketing.generator.service.SchedulerLockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DeadLetterAlertSchedulerTest {

    @Mock
    private QueueMonitorService queueMonitorService;
    @Mock
    private SchedulerLockService schedulerLockService;
    @Mock
    private AlertDeliveryService alertDeliveryService;

    private DeadLetterAlertScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new DeadLetterAlertScheduler(queueMonitorService, schedulerLockService, alertDeliveryService);
        ReflectionTestUtils.setField(scheduler, "threshold", 5);
        ReflectionTestUtils.setField(scheduler, "deliveryCooldownMinutes", 30);
    }

    @Test
    void checkAndAlert_returnsCountBelowThreshold() {
        when(queueMonitorService.deadLetterCount()).thenReturn(3L);
        assertEquals(3L, scheduler.checkAndAlert());
        verify(alertDeliveryService, never()).deliver(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void checkAndAlert_returnsCountAtThreshold() {
        when(queueMonitorService.deadLetterCount()).thenReturn(5L);
        assertEquals(5L, scheduler.checkAndAlert());
        verify(alertDeliveryService).deliver(eq("queue_backlog"), eq("critical"), anyString(), anyString());
    }

    @Test
    void checkAndAlert_belowThreshold_doesNotDeliver() {
        when(queueMonitorService.deadLetterCount()).thenReturn(4L);
        scheduler.checkAndAlert();
        verify(alertDeliveryService, never()).deliver(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void checkAndAlert_respectsCooldown() {
        when(queueMonitorService.deadLetterCount()).thenReturn(9L);

        scheduler.checkAndAlert();
        scheduler.checkAndAlert();

        // 30 分钟冷却内只投递一次
        verify(alertDeliveryService, times(1)).deliver(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void checkAndAlert_zeroCooldown_deliversEachTime() {
        ReflectionTestUtils.setField(scheduler, "deliveryCooldownMinutes", 0);
        when(queueMonitorService.deadLetterCount()).thenReturn(9L);

        scheduler.checkAndAlert();
        scheduler.checkAndAlert();

        verify(alertDeliveryService, times(2)).deliver(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void alertIfExceeded_runsWhenLockAcquired() {
        when(schedulerLockService.tryLock("dead-letter-alert", 60)).thenReturn(true);
        when(queueMonitorService.deadLetterCount()).thenReturn(2L);

        scheduler.alertIfExceeded();

        verify(queueMonitorService).deadLetterCount();
        verify(schedulerLockService).unlock("dead-letter-alert");
    }

    @Test
    void alertIfExceeded_skipsWhenLockNotAcquired() {
        when(schedulerLockService.tryLock("dead-letter-alert", 60)).thenReturn(false);

        scheduler.alertIfExceeded();

        verify(queueMonitorService, never()).deadLetterCount();
        verify(schedulerLockService, never()).unlock("dead-letter-alert");
    }
}
