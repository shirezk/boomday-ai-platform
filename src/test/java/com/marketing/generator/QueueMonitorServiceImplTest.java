package com.marketing.generator;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.QueueJobLogMapper;
import com.marketing.generator.service.QueueMonitorService;
import com.marketing.generator.service.TaskQueueService;
import com.marketing.generator.service.impl.QueueMonitorServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class QueueMonitorServiceImplTest {

    @Mock
    private QueueJobLogMapper queueJobLogMapper;
    @Mock
    private GenTaskMapper genTaskMapper;
    @Mock
    private TaskQueueService taskQueueService;

    private QueueMonitorService service;

    @BeforeEach
    void setUp() {
        service = new QueueMonitorServiceImpl(queueJobLogMapper, genTaskMapper, taskQueueService);
    }

    @Test
    void listDeadLetters_returnsPagedFailedTasks() {
        GenTask t = new GenTask();
        t.setId(1L);
        t.setStatus("FAILED");
        t.setAttemptCount(3);
        Page<GenTask> page = new Page<>(1, 20, 1);
        page.setRecords(List.of(t));
        when(genTaskMapper.selectPage(any(Page.class), any())).thenReturn(page);

        Page<GenTask> result = service.listDeadLetters(1, 20);

        assertEquals(1, result.getRecords().size());
        assertEquals(1L, result.getTotal());
    }

    @Test
    void deadLetterCount_delegatesToMapper() {
        when(genTaskMapper.countDeadLetters(3)).thenReturn(7L);
        assertEquals(7L, service.deadLetterCount());
    }
}
