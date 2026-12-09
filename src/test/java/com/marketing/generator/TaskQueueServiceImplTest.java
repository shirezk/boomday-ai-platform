package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.TaskCancelledException;
import com.marketing.generator.engine.GenerationEngine;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.impl.TaskQueueServiceImpl;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TaskQueueServiceImplTest {

    @Mock
    private GenTaskMapper genTaskMapper;
    @Mock
    private GenerationEngine generationEngine;
    @Mock
    private NotificationService notificationService;
    @Mock
    private com.marketing.generator.service.TaskRefundService taskRefundService;

    private TaskQueueServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TaskQueueServiceImpl(genTaskMapper, generationEngine,
                new SimpleMeterRegistry(), notificationService, taskRefundService);
        ReflectionTestUtils.setField(service, "self", service);
    }

    @Test
    void processAsync_skipsWhenClaimFails() {
        when(genTaskMapper.claimForExecution(eq(1L), anyString())).thenReturn(0);

        service.processAsync(1L);

        verify(generationEngine, never()).routeAndProcess(any());
    }

    @Test
    void processAsync_successFinishesTask() {
        GenTask task = task(1L, 0);
        when(genTaskMapper.claimForExecution(eq(1L), anyString())).thenReturn(1);
        when(genTaskMapper.selectById(1L)).thenReturn(task);

        service.processAsync(1L);

        verify(generationEngine).routeAndProcess(task);
        verify(genTaskMapper).finishSuccess(eq(1L), any());
    }

    @Test
    void processAsync_failureReschedules() {
        GenTask task = task(2L, 1);
        when(genTaskMapper.claimForExecution(eq(2L), anyString())).thenReturn(1);
        when(genTaskMapper.selectById(2L)).thenReturn(task);
        org.mockito.Mockito.doThrow(new IllegalStateException("boom"))
                .when(generationEngine).routeAndProcess(task);

        service.processAsync(2L);

        verify(genTaskMapper).reschedule(eq(2L), any(LocalDateTime.class), anyString());
        verify(genTaskMapper, never()).finishFailed(anyLong(), anyString(), any());
    }

    @Test
    void processAsync_failureAtMaxMarksFailed() {
        GenTask task = task(3L, 3);
        when(genTaskMapper.claimForExecution(eq(3L), anyString())).thenReturn(1);
        when(genTaskMapper.selectById(3L)).thenReturn(task);
        org.mockito.Mockito.doThrow(new IllegalStateException("boom"))
                .when(generationEngine).routeAndProcess(task);

        service.processAsync(3L);

        verify(genTaskMapper).finishFailed(eq(3L), anyString(), any());
    }

    @Test
    void recoverAndDispatch_resetsStaleRunning() {
        GenTask stale = task(4L, 1);
        when(genTaskMapper.selectStaleRunning(20)).thenReturn(List.of(stale));
        when(genTaskMapper.selectDuePendingIds(20)).thenReturn(List.of());

        int processed = service.recoverAndDispatch();

        assertEquals(1, processed);
        verify(genTaskMapper).reschedule(eq(4L), any(LocalDateTime.class), anyString());
    }

    /* ---------- B3 取消信号与检查点 ---------- */

    @Test
    void cancel_pendingTask_isCancelledImmediately() {
        when(genTaskMapper.selectById(10L)).thenReturn(taskWithStatus(10L, "PENDING"));

        service.cancel(10L);

        verify(genTaskMapper).updateById(any(GenTask.class));
        verify(genTaskMapper, never()).requestCancel(anyLong());
    }

    @Test
    void cancel_runningTask_requestsCancelSignal() {
        when(genTaskMapper.selectById(11L)).thenReturn(taskWithStatus(11L, "RUNNING"));
        when(genTaskMapper.requestCancel(11L)).thenReturn(1);

        service.cancel(11L);

        verify(genTaskMapper).requestCancel(11L);
        verify(genTaskMapper, never()).updateById(any());
    }

    @Test
    void cancel_runningTask_raceReturnsZero_throws() {
        when(genTaskMapper.selectById(11L)).thenReturn(taskWithStatus(11L, "RUNNING"));
        when(genTaskMapper.requestCancel(11L)).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.cancel(11L));
        assertEquals(400, ex.getCode());
    }

    @Test
    void cancel_successTask_throws400() {
        when(genTaskMapper.selectById(12L)).thenReturn(taskWithStatus(12L, "SUCCESS"));
        BusinessException ex = assertThrows(BusinessException.class, () -> service.cancel(12L));
        assertEquals(400, ex.getCode());
    }

    @Test
    void processAsync_cancelBeforeExecution_skipsEngineAndFinishesCancelled() {
        when(genTaskMapper.claimForExecution(eq(20L), anyString())).thenReturn(1);
        when(genTaskMapper.selectById(20L)).thenReturn(taskWithCancel(20L, 1));

        service.processAsync(20L);

        verify(generationEngine, never()).routeAndProcess(any());
        verify(genTaskMapper).finishCancelled(eq(20L), any());
        verify(genTaskMapper, never()).finishSuccess(anyLong(), any());
    }

    @Test
    void processAsync_cancelAfterExecution_discardsResult() {
        when(genTaskMapper.claimForExecution(eq(21L), anyString())).thenReturn(1);
        // 第1次(取任务)、第2次(执行前检查点)返回未取消；第3次(执行后检查点)返回已取消
        when(genTaskMapper.selectById(21L))
                .thenReturn(taskWithCancel(21L, 0))
                .thenReturn(taskWithCancel(21L, 0))
                .thenReturn(taskWithCancel(21L, 1));

        service.processAsync(21L);

        verify(generationEngine).routeAndProcess(any());
        verify(genTaskMapper).finishCancelled(eq(21L), any());
        verify(genTaskMapper, never()).finishSuccess(anyLong(), any());
    }

    @Test
    void checkCancelled_throwsWhenFlagSet() {
        when(genTaskMapper.selectById(30L)).thenReturn(taskWithCancel(30L, 1));
        assertThrows(TaskCancelledException.class, () -> service.checkCancelled(30L));
    }

    @Test
    void checkCancelled_okWhenFlagAbsent() {
        when(genTaskMapper.selectById(31L)).thenReturn(taskWithCancel(31L, 0));
        service.checkCancelled(31L); // 不抛
    }

    private GenTask taskWithStatus(Long id, String status) {
        GenTask task = task(id, 0);
        task.setStatus(status);
        return task;
    }

    private GenTask taskWithCancel(Long id, int cancelRequested) {
        GenTask task = task(id, 0);
        task.setStatus("RUNNING");
        task.setCancelRequested(cancelRequested);
        return task;
    }

    private GenTask task(Long id, int attempts) {
        GenTask task = new GenTask();
        task.setId(id);
        task.setStatus("RUNNING");
        task.setAttemptCount(attempts);
        task.setCreateTime(LocalDateTime.now().minusMinutes(1));
        return task;
    }
}
