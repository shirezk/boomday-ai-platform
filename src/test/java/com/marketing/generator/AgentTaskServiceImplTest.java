package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.AgentTask;
import com.marketing.generator.integration.MinimaxMediaClient;
import com.marketing.generator.mapper.AgentTaskMapper;
import com.marketing.generator.service.AgentSessionService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.LlmDispatchService;
import com.marketing.generator.service.LlmModelService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.UserLlmService;
import com.marketing.generator.service.impl.AgentTaskServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentTaskServiceImplTest {

    @Mock
    private AgentTaskMapper agentTaskMapper;
    @Mock
    private Executor taskExecutor;
    @Mock
    private LlmDispatchService llmDispatchService;
    @Mock
    private PointsService pointsService;
    @Mock
    private UserLlmService userLlmService;
    @Mock
    private LlmModelService llmModelService;
    @Mock
    private MinimaxMediaClient minimaxMediaClient;
    @Mock
    private FeaturePointsService featurePointsService;
    @Mock
    private AgentSessionService agentSessionService;

    private AgentTaskServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AgentTaskServiceImpl(agentTaskMapper, taskExecutor, llmDispatchService,
                pointsService, userLlmService, llmModelService, minimaxMediaClient,
                featurePointsService, agentSessionService);
    }

    @Test
    void reconnectStream_terminalReplaysAndCompletes() {
        AgentTask task = new AgentTask();
        task.setId(11L);
        task.setUserId(5L);
        task.setTitle("t");
        task.setStatus("completed");
        task.setMessages("[{\"type\":\"text\",\"content\":\"hi\"}]");
        when(agentTaskMapper.selectById(11L)).thenReturn(task);

        SseEmitter emitter = service.reconnectStream(11L, 5L);

        assertNotNull(emitter);
        org.mockito.Mockito.verify(agentSessionService).touch(11L);
    }

    @Test
    void reconnectStream_rejectsOtherUser() {
        AgentTask task = new AgentTask();
        task.setId(11L);
        task.setUserId(9L);
        task.setStatus("completed");
        when(agentTaskMapper.selectById(11L)).thenReturn(task);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.reconnectStream(11L, 5L));
        assertEquals(403, ex.getCode());
    }

    @Test
    void reconnectStream_throwsWhenMissing() {
        when(agentTaskMapper.selectById(404L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.reconnectStream(404L, 5L));
        assertEquals(404, ex.getCode());
    }
}
