package com.marketing.generator;

import com.marketing.generator.entity.AgentSseSession;
import com.marketing.generator.mapper.AgentSseSessionMapper;
import com.marketing.generator.service.impl.AgentSessionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentSessionServiceImplTest {

    @Mock
    private AgentSseSessionMapper mapper;

    private AgentSessionServiceImpl svc;

    @BeforeEach
    void setUp() {
        svc = new AgentSessionServiceImpl(mapper);
    }

    @Test
    void openSession_insertsWhenAbsent() {
        when(mapper.findBySessionKey("task:7")).thenReturn(null);
        svc.openSession(100L, 7L);

        ArgumentCaptor<AgentSseSession> cap = ArgumentCaptor.forClass(AgentSseSession.class);
        verify(mapper).insert(cap.capture());
        AgentSseSession s = cap.getValue();
        assertEquals(100L, s.getUserId());
        assertEquals(7L, s.getTaskId());
        assertEquals("task:7", s.getSessionKey());
        assertEquals("active", s.getStatus());
        assertNotNull(s.getLastActiveAt());
        verify(mapper, never()).updateById(any());
    }

    @Test
    void openSession_updatesWhenPresent() {
        AgentSseSession existing = new AgentSseSession();
        existing.setId(5L);
        existing.setStatus("closed");
        when(mapper.findBySessionKey("task:7")).thenReturn(existing);

        svc.openSession(100L, 7L);

        verify(mapper, never()).insert(any());
        ArgumentCaptor<AgentSseSession> cap = ArgumentCaptor.forClass(AgentSseSession.class);
        verify(mapper).updateById(cap.capture());
        assertEquals(5L, cap.getValue().getId());
        assertEquals("active", cap.getValue().getStatus());
    }

    @Test
    void touchCloseExpire_delegateToMapper() {
        svc.touch(1L);
        verify(mapper).touchLastActive("task:1");

        svc.close(1L);
        verify(mapper).updateStatus("task:1", "closed");

        svc.expire(1L);
        verify(mapper).updateStatus("task:1", "expired");
    }

    @Test
    void expireStale_returnsCount() {
        when(mapper.expireStale(any())).thenReturn(3);
        assertEquals(3, svc.expireStale(Duration.ofHours(2)));
    }

    @Test
    void dbException_isSwallowed() {
        when(mapper.findBySessionKey(anyString())).thenThrow(new RuntimeException("db down"));
        assertDoesNotThrow(() -> svc.openSession(1L, 1L));

        when(mapper.expireStale(any())).thenThrow(new RuntimeException("db down"));
        assertEquals(0, svc.expireStale(Duration.ofHours(1)));
    }
}
