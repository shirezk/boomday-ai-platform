package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.service.RefreshTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(redisTemplate);
    }

    @Test
    void issueStoresTokenWithTtl() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        String token = service.issue(10L);

        assertNotNull(token);
        assertEquals(32, token.length());
        ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
        verify(valueOperations).set(eq("auth:refresh:" + token), eq("10"), ttl.capture());
        assertEquals(Duration.ofDays(7), ttl.getValue());
    }

    @Test
    void consumeReturnsUserIdAndDeletes() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("auth:refresh:abc")).thenReturn("10");

        assertEquals(10L, service.consume("abc"));
        verify(redisTemplate).delete("auth:refresh:abc");
    }

    @Test
    void consumeUnknownTokenRejected() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.consume("missing"));
        assertEquals(401, ex.getCode());
    }

    @Test
    void blankTokenRejected() {
        BusinessException ex = assertThrows(BusinessException.class, () -> service.consume(" "));
        assertEquals(401, ex.getCode());
    }
}
