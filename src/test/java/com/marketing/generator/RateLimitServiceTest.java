package com.marketing.generator;

import com.marketing.generator.service.RateLimitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RateLimitServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private RateLimitService service;

    @BeforeEach
    void setUp() {
        service = new RateLimitService(redisTemplate);
    }

    @Test
    void firstRequestSetsWindowExpiry() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment("ratelimit:generate:u1")).thenReturn(1L);

        assertTrue(service.allow("ratelimit:generate:u1", 20, Duration.ofSeconds(60)));

        verify(redisTemplate).expire(eq("ratelimit:generate:u1"), eq(Duration.ofSeconds(60)));
    }

    @Test
    void overLimitIsRejected() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString())).thenReturn(21L);

        assertFalse(service.allow("ratelimit:generate:u1", 20, Duration.ofSeconds(60)));
    }

    @Test
    void redisFailureFailsOpen() {
        when(redisTemplate.opsForValue()).thenThrow(new IllegalStateException("redis down"));

        assertTrue(service.allow("ratelimit:generate:u1", 20, Duration.ofSeconds(60)));
        verify(redisTemplate, org.mockito.Mockito.never()).expire(anyString(), any(Duration.class));
    }
}
