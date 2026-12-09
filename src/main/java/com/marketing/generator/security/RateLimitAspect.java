package com.marketing.generator.security;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;

@Aspect
@Component
public class RateLimitAspect {

    private final RateLimitService rateLimitService;

    public RateLimitAspect(RateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        String key = "ratelimit:" + rateLimit.name() + ":" + identity();
        boolean allowed = rateLimitService.allow(key, rateLimit.limit(),
                Duration.ofSeconds(rateLimit.windowSeconds()));
        if (!allowed) {
            throw new BusinessException(429, "请求过于频繁，请稍后再试");
        }
        return joinPoint.proceed();
    }

    private String identity() {
        Long userId = SecurityUtil.currentUserId();
        if (userId != null) {
            return "u" + userId;
        }
        return "ip" + clientIp();
    }

    private String clientIp() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return "unknown";
        }
        HttpServletRequest request = attributes.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(realIp)) {
            return realIp.trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }
}
