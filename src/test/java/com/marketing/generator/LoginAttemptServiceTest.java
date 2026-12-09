package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.service.LoginAttemptService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginAttemptServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        service = new LoginAttemptService(redisTemplate);
    }

    @Test
    void lockedAccountRejectsLogin() {
        when(redisTemplate.hasKey("login:lock:user:alice")).thenReturn(true);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.assertNotLocked("user", "alice"));

        assertEquals(423, ex.getCode());
    }

    @Test
    void fifthFailureLocksAccount() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment("login:fail:user:bob")).thenReturn(5L);

        service.onFailure("user", "bob");

        verify(valueOperations).set(eq("login:lock:user:bob"), eq("1"),
                eq(LoginAttemptService.LOCK_DURATION));
        verify(redisTemplate).delete("login:fail:user:bob");
    }

    @Test
    void belowThresholdDoesNotLock() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString())).thenReturn(4L);

        service.onFailure("user", "carol");

        verify(valueOperations, never()).set(anyString(), anyString(),
                org.mockito.ArgumentMatchers.any(java.time.Duration.class));
    }

    @Test
    void redisFailureDoesNotBlockLogin() {
        when(redisTemplate.opsForValue()).thenThrow(new IllegalStateException("redis down"));

        service.onFailure("user", "dave");
        service.onSuccess("user", "dave");
    }
}
