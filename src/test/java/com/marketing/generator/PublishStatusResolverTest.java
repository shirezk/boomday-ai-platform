package com.marketing.generator;

import com.marketing.generator.service.impl.PublishStatusResolver;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublishStatusResolverTest {

    @Test
    void testMapAitoEarnStatus() {
        assertEquals("success", PublishStatusResolver.mapAitoEarnStatus("SUCCESS"));
        assertEquals("success", PublishStatusResolver.mapAitoEarnStatus("completed"));
        assertEquals("failed", PublishStatusResolver.mapAitoEarnStatus("FAILED"));
        assertEquals("pending", PublishStatusResolver.mapAitoEarnStatus("processing"));
        assertEquals("pending", PublishStatusResolver.mapAitoEarnStatus(null));
    }

    @Test
    void testResolveFinalStatus() {
        assertEquals("completed", PublishStatusResolver.resolveFinalStatus(2, 2, 0, 0));
        assertEquals("partial_success", PublishStatusResolver.resolveFinalStatus(2, 1, 1, 0));
        assertEquals("failed", PublishStatusResolver.resolveFinalStatus(2, 0, 2, 0));
        assertEquals("publishing", PublishStatusResolver.resolveFinalStatus(2, 1, 0, 1));
        assertEquals("failed", PublishStatusResolver.resolveFinalStatus(0, 0, 0, 0));
    }

    @Test
    void testNextRetryBackoff() {
        LocalDateTime now = LocalDateTime.now();
        assertTrue(PublishStatusResolver.nextRetryAt(1).isAfter(now.plusMinutes(1)));
        assertTrue(PublishStatusResolver.nextRetryAt(5).isBefore(now.plusMinutes(31)));
    }

    @Test
    void testCanCancelAndTerminal() {
        assertTrue(PublishStatusResolver.canCancel("pending"));
        assertTrue(PublishStatusResolver.canCancel("paused"));
        assertFalse(PublishStatusResolver.canCancel("publishing"));
        assertFalse(PublishStatusResolver.canCancel("completed"));
        assertFalse(PublishStatusResolver.canCancel("cancelled"));

        assertTrue(PublishStatusResolver.isTerminal("completed"));
        assertTrue(PublishStatusResolver.isTerminal("partial_success"));
        assertTrue(PublishStatusResolver.isTerminal("cancelled"));
        assertFalse(PublishStatusResolver.isTerminal("pending"));
        assertFalse(PublishStatusResolver.isTerminal("paused"));
        assertFalse(PublishStatusResolver.isTerminal("failed"));
    }
}
