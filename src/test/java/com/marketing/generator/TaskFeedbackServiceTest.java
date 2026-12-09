package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.TaskFeedbackRequest;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.TaskFeedback;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.TaskFeedbackMapper;
import com.marketing.generator.service.TaskFeedbackService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskFeedbackServiceTest {

    @Mock
    private TaskFeedbackMapper taskFeedbackMapper;
    @Mock
    private GenTaskMapper genTaskMapper;

    private TaskFeedbackService service;

    @BeforeEach
    void setUp() {
        service = new TaskFeedbackService(taskFeedbackMapper, genTaskMapper);
    }

    private GenTask task(Long userId, String status) {
        GenTask task = new GenTask();
        task.setId(7L);
        task.setUserId(userId);
        task.setStatus(status);
        task.setLlmModel("deepseek-v4");
        task.setTemplateId(12L);
        return task;
    }

    @Test
    void usefulFeedback_insertsRecord() {
        when(genTaskMapper.selectById(7L)).thenReturn(task(10L, "SUCCESS"));
        when(taskFeedbackMapper.selectOne(any())).thenReturn(null);

        TaskFeedbackRequest request = new TaskFeedbackRequest();
        request.setRating("useful");
        service.submit(10L, 7L, request);

        ArgumentCaptor<TaskFeedback> captor = ArgumentCaptor.forClass(TaskFeedback.class);
        verify(taskFeedbackMapper).insert(captor.capture());
        assertEquals("useful", captor.getValue().getRating());
        assertEquals(10L, captor.getValue().getUserId());
        assertEquals("deepseek-v4", captor.getValue().getModel());
        assertEquals("template:12", captor.getValue().getPromptVersion());
    }

    @Test
    void legacyLike_mapsToUseful() {
        when(genTaskMapper.selectById(7L)).thenReturn(task(10L, "SUCCESS"));
        when(taskFeedbackMapper.selectOne(any())).thenReturn(null);

        TaskFeedbackRequest request = new TaskFeedbackRequest();
        request.setRating("like");
        service.submit(10L, 7L, request);

        ArgumentCaptor<TaskFeedback> captor = ArgumentCaptor.forClass(TaskFeedback.class);
        verify(taskFeedbackMapper).insert(captor.capture());
        assertEquals("useful", captor.getValue().getRating());
    }

    @Test
    void errorFeedback_keepsReason() {
        when(genTaskMapper.selectById(7L)).thenReturn(task(10L, "FAILED"));
        when(taskFeedbackMapper.selectOne(any())).thenReturn(null);

        TaskFeedbackRequest request = new TaskFeedbackRequest();
        request.setRating("error");
        request.setReason("fact");
        request.setDetail("数据不准确");
        service.submit(10L, 7L, request);

        ArgumentCaptor<TaskFeedback> captor = ArgumentCaptor.forClass(TaskFeedback.class);
        verify(taskFeedbackMapper).insert(captor.capture());
        assertEquals("error", captor.getValue().getRating());
        assertEquals("fact", captor.getValue().getReason());
    }

    @Test
    void otherUsersTask_isRejected() {
        when(genTaskMapper.selectById(7L)).thenReturn(task(99L, "SUCCESS"));

        TaskFeedbackRequest request = new TaskFeedbackRequest();
        request.setRating("useful");
        assertThrows(BusinessException.class, () -> service.submit(10L, 7L, request));
        verify(taskFeedbackMapper, never()).insert(any(TaskFeedback.class));
    }

    @Test
    void invalidRating_isRejected() {
        when(genTaskMapper.selectById(7L)).thenReturn(task(10L, "SUCCESS"));

        TaskFeedbackRequest request = new TaskFeedbackRequest();
        request.setRating("awesome");
        assertThrows(BusinessException.class, () -> service.submit(10L, 7L, request));
    }
}
