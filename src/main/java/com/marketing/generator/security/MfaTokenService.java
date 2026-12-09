package com.marketing.generator.security;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class MfaTokenService {

    private static final String KEY_PREFIX = "mfa:token:";
    private static final long TTL_MINUTES = 5;

    private final StringRedisTemplate redis;

    public MfaTokenService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public String issue(Long adminId) {
        String token = UUID.randomUUID().toString().replace("-", "");
        redis.opsForValue().set(KEY_PREFIX + token, String.valueOf(adminId), TTL_MINUTES, TimeUnit.MINUTES);
        return token;
    }

    public Long validate(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String val = redis.opsForValue().get(KEY_PREFIX + token);
        if (val == null) {
            return null;
        }
        return Long.valueOf(val);
    }

    public void revoke(String token) {
        if (token != null && !token.isBlank()) {
            redis.delete(KEY_PREFIX + token);
        }
    }
}
