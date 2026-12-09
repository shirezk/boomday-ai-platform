package com.marketing.generator.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 基于 Redis 的固定窗口限流。
 * Redis 异常时放行（fail-open），保证限流组件故障不影响核心链路。
 */
@Slf4j
@Service
public class RateLimitService {

    private final StringRedisTemplate redisTemplate;

    public RateLimitService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public boolean allow(String key, int limit, Duration window) {
        if (limit <= 0) {
            return true;
        }
        try {
            Long count = redisTemplate.opsForValue().increment(key);
            if (count == null) {
                return true;
            }
            if (count == 1L) {
                redisTemplate.expire(key, window);
            }
            return count <= limit;
        } catch (Exception e) {
            log.warn("限流依赖 Redis 不可用，放行请求 key={}: {}", key, e.getMessage());
            return true;
        }
    }
}
