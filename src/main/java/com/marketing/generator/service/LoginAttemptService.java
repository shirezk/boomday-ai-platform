package com.marketing.generator.service;

import com.marketing.generator.common.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 登录失败锁定：同一账号连续失败达到阈值后锁定一段时间，防止暴力破解。
 * Redis 异常时降级为不锁定（fail-open）。
 */
@Slf4j
@Service
public class LoginAttemptService {

    public static final int MAX_FAILURES = 5;
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final StringRedisTemplate redisTemplate;

    public LoginAttemptService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void assertNotLocked(String scope, String username) {
        boolean locked;
        try {
            locked = Boolean.TRUE.equals(redisTemplate.hasKey(lockKey(scope, username)));
        } catch (Exception e) {
            log.warn("读取登录锁定状态异常，放行本次登录: {}", e.getMessage());
            return;
        }
        if (!locked) {
            return;
        }
        throw new BusinessException(423, "登录失败次数过多，请 "
                + LOCK_DURATION.toMinutes() + " 分钟后再试");
    }

    public void onFailure(String scope, String username) {
        try {
            Long failures = redisTemplate.opsForValue().increment(failKey(scope, username));
            if (failures == null || failures < MAX_FAILURES) {
                return;
            }
            redisTemplate.opsForValue().set(lockKey(scope, username), "1", LOCK_DURATION);
            redisTemplate.delete(failKey(scope, username));
            log.warn("账号连续登录失败已锁定, scope={}, username={}", scope, username);
        } catch (Exception e) {
            log.warn("记录登录失败次数异常: {}", e.getMessage());
        }
    }

    public void onSuccess(String scope, String username) {
        try {
            redisTemplate.delete(failKey(scope, username));
        } catch (Exception e) {
            log.warn("清理登录失败次数异常: {}", e.getMessage());
        }
    }

    private String failKey(String scope, String username) {
        return "login:fail:" + scope + ":" + username;
    }

    private String lockKey(String scope, String username) {
        return "login:lock:" + scope + ":" + username;
    }
}
