package com.marketing.generator.service;

import com.marketing.generator.entity.SysUserLoginLog;
import com.marketing.generator.mapper.SysUserLoginLogMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

/**
 * 用户登录记录：登录成功/失败时写入，供管理端用户 360 工作台排查异常登录。
 */
@Slf4j
@Service
public class UserLoginLogService {

    private final SysUserLoginLogMapper sysUserLoginLogMapper;

    public UserLoginLogService(SysUserLoginLogMapper sysUserLoginLogMapper) {
        this.sysUserLoginLogMapper = sysUserLoginLogMapper;
    }

    public void record(Long userId, String username, boolean success, String message) {
        try {
            HttpServletRequest request = currentRequest();
            SysUserLoginLog log = new SysUserLoginLog();
            log.setUserId(userId);
            log.setUsername(truncate(username, 64));
            log.setSuccess(success ? 1 : 0);
            log.setIp(request == null ? null : resolveIp(request));
            log.setUserAgent(request == null ? null : truncate(request.getHeader("User-Agent"), 500));
            log.setMessage(truncate(message, 255));
            log.setCreateTime(LocalDateTime.now());
            sysUserLoginLogMapper.insert(log);
        } catch (Exception e) {
            log.debug("写入用户登录记录失败: {}", e.getMessage());
        }
    }

    private HttpServletRequest currentRequest() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? null : attributes.getRequest();
    }

    private String resolveIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
