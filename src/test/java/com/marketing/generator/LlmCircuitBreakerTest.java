package com.marketing.generator;

import com.marketing.generator.service.LlmCircuitBreaker;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LlmCircuitBreakerTest {

    @Test
    void opensAfterThresholdAndResetsOnSuccess() {
        LlmCircuitBreaker breaker = new LlmCircuitBreaker();
        ReflectionTestUtils.setField(breaker, "failureThreshold", 2);
        ReflectionTestUtils.setField(breaker, "openMs", 60_000L);

        assertTrue(breaker.allow("m1"));
        breaker.onFailure("m1");
        assertTrue(breaker.allow("m1"));
        breaker.onFailure("m1");

        assertFalse(breaker.allow("m1"));
        assertEquals(2, breaker.failures("m1"));

        breaker.onSuccess("m1");
        assertTrue(breaker.allow("m1"));
        assertEquals(0, breaker.failures("m1"));
    }

    @Test
    void halfOpenAfterWindow() {
        LlmCircuitBreaker breaker = new LlmCircuitBreaker();
        ReflectionTestUtils.setField(breaker, "failureThreshold", 1);
        ReflectionTestUtils.setField(breaker, "openMs", 1L);
        breaker.onFailure("m2");
        try {
            Thread.sleep(5);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        assertTrue(breaker.allow("m2"));
    }
}
