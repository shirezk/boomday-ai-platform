package com.marketing.generator.service;

import com.marketing.generator.common.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

/**
 * Refresh Token：随机不透明令牌存 Redis，换取时一次性消费并轮换，降低长期凭证泄露风险。
 */
@Slf4j
@Service
public class RefreshTokenService {

    private static final Duration TTL = Duration.ofDays(7);

    private final StringRedisTemplate redisTemplate;

    public RefreshTokenService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public String issue(Long userId) {
        String token = UUID.randomUUID().toString().replace("-", "");
        try {
            redisTemplate.opsForValue().set(key(token), String.valueOf(userId), TTL);
        } catch (Exception e) {
            log.warn("保存 refresh token 失败: {}", e.getMessage());
            throw new BusinessException(503, "登录服务暂不可用，请稍后再试");
        }
        return token;
    }

    /**
     * 校验并消费 refresh token（一次性），返回用户 ID。
     */
    public Long consume(String token) {
        if (token == null || token.isBlank()) {
            throw new BusinessException(401, "refreshToken 不能为空");
        }
        String cacheKey = key(token);
        String value;
        try {
            value = redisTemplate.opsForValue().get(cacheKey);
            if (value != null) {
                redisTemplate.delete(cacheKey);
            }
        } catch (Exception e) {
            throw new BusinessException(503, "登录服务暂不可用，请稍后再试");
        }
        if (value == null) {
            throw new BusinessException(401, "refreshToken 无效或已过期");
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException e) {
            throw new BusinessException(401, "refreshToken 无效");
        }
    }

    private String key(String token) {
        return "auth:refresh:" + token;
    }
}
