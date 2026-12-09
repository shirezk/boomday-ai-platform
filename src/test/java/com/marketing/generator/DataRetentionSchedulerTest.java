package com.marketing.generator;

import com.marketing.generator.scheduler.DataRetentionScheduler;
import com.marketing.generator.service.DataRetentionService;
import com.marketing.generator.service.SchedulerLockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataRetentionSchedulerTest {

    @Mock
    private DataRetentionService dataRetentionService;
    @Mock
    private SchedulerLockService schedulerLockService;

    private DataRetentionScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new DataRetentionScheduler(dataRetentionService, schedulerLockService);
    }

    @Test
    void run_executesWhenLockAcquired() {
        when(schedulerLockService.tryLock("data-retention-cleanup", 600)).thenReturn(true);

        scheduler.run();

        verify(dataRetentionService).run();
        verify(schedulerLockService).unlock("data-retention-cleanup");
    }

    @Test
    void run_skipsWhenLockNotAcquired() {
        when(schedulerLockService.tryLock("data-retention-cleanup", 600)).thenReturn(false);

        scheduler.run();

        verify(dataRetentionService, never()).run();
        verify(schedulerLockService, never()).unlock("data-retention-cleanup");
    }
}
