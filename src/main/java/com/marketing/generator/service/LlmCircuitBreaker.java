package com.marketing.generator.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 轻量模型熔断器：连续失败达到阈值后打开一段时间，期间直接跳过该模型。
 * 健康状态与模型 enabled 配置分离，恢复后无需人工改配置。
 */
@Component
public class LlmCircuitBreaker {

    private final Map<String, State> states = new ConcurrentHashMap<>();

    @Value("${app.llm.circuit-failure-threshold:3}")
    private int failureThreshold = 3;

    @Value("${app.llm.circuit-open-ms:60000}")
    private long openMs = 60_000L;

    public boolean allow(String key) {
        if (key == null) {
            return false;
        }
        State state = states.get(key);
        if (state == null) {
            return true;
        }
        synchronized (state) {
            if (state.openUntil > 0 && System.currentTimeMillis() < state.openUntil) {
                return false;
            }
            if (state.openUntil > 0) {
                // 半开：允许一次探测
                state.openUntil = 0;
                state.failures = 0;
            }
            return true;
        }
    }

    public void onSuccess(String key) {
        State state = states.get(key);
        if (state != null) {
            synchronized (state) {
                state.failures = 0;
                state.openUntil = 0;
            }
        }
    }

    public void onFailure(String key) {
        State state = states.computeIfAbsent(key, k -> new State());
        synchronized (state) {
            state.failures++;
            if (state.failures >= failureThreshold) {
                state.openUntil = System.currentTimeMillis() + openMs;
            }
        }
    }

    public void reset(String key) {
        states.remove(key);
    }

    public int failures(String key) {
        State state = states.get(key);
        return state == null ? 0 : state.failures;
    }

    private static final class State {
        private int failures;
        private long openUntil;
    }
}
