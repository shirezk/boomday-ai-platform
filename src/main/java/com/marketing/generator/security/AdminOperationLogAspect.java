package com.marketing.generator.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.OperationLog;
import com.marketing.generator.entity.SysAdmin;
import com.marketing.generator.mapper.OperationLogMapper;
import com.marketing.generator.mapper.SysAdminMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * 管理端写操作审计。
 * 自动记录 POST/PUT/PATCH/DELETE 请求的操作人、模块、对象、参数与结果，
 * 避免每个控制器重复写日志。敏感字段在写入前脱敏。
 */
@Slf4j
@Aspect
@Component
public class AdminOperationLogAspect {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "oldPassword", "newPassword", "apiKey", "totpCode", "secret", "token"
    );
    private static final Set<String> SKIP_PATHS = Set.of(
            "/api/admin/login", "/api/admin/totp/verify", "/api/admin/totp/bind-and-login",
            "/api/admin/totp/setup", "/api/admin/totp/bind"
    );

    private final OperationLogMapper operationLogMapper;
    private final SysAdminMapper sysAdminMapper;

    public AdminOperationLogAspect(OperationLogMapper operationLogMapper, SysAdminMapper sysAdminMapper) {
        this.operationLogMapper = operationLogMapper;
        this.sysAdminMapper = sysAdminMapper;
    }

    @Around("execution(* com.marketing.generator.controller.admin..*(..))")
    public Object record(ProceedingJoinPoint joinPoint) throws Throwable {
        HttpServletRequest request = currentRequest();
        String path = request == null ? "" : request.getRequestURI();
        String method = request == null ? "" : request.getMethod();
        boolean writeOperation = "POST".equalsIgnoreCase(method)
                || "PUT".equalsIgnoreCase(method)
                || "PATCH".equalsIgnoreCase(method)
                || "DELETE".equalsIgnoreCase(method);
        if (!writeOperation || SKIP_PATHS.contains(path)) {
            return joinPoint.proceed();
        }

        long start = System.currentTimeMillis();
        boolean success = true;
        String error = null;
        try {
            return joinPoint.proceed();
        } catch (Throwable throwable) {
            success = false;
            error = throwable.getMessage();
            throw throwable;
        } finally {
            try {
                saveLog(request, method, path, joinPoint, success, error, System.currentTimeMillis() - start);
            } catch (Exception e) {
                log.warn("写入操作审计日志失败: {}", e.getMessage());
            }
        }
    }

    private void saveLog(HttpServletRequest request, String method, String path, ProceedingJoinPoint joinPoint,
                         boolean success, String error, long costMs) {
        Long adminId = SecurityUtil.currentUserId();
        if (adminId == null) {
            return;
        }
        OperationLog log = new OperationLog();
        log.setAdminId(adminId);
        SysAdmin admin = sysAdminMapper.selectById(adminId);
        log.setAdminUsername(admin == null ? null : admin.getUsername());
        log.setModule(resolveModule(path));
        log.setAction(method.toUpperCase() + " " + joinPoint.getSignature().getName());
        log.setTargetType(resolveModule(path));
        log.setTargetId(resolveTargetId(path));
        log.setIp(resolveIp(request));
        log.setRequestPath(path);
        log.setResult(success ? "success" : "failure");
        log.setDetail(buildDetail(request, joinPoint, success, error, costMs));
        log.setCreateTime(LocalDateTime.now());
        operationLogMapper.insert(log);
    }

    private String buildDetail(HttpServletRequest request, ProceedingJoinPoint joinPoint,
                               boolean success, String error, long costMs) {
        ObjectNode detail = JSON.createObjectNode();
        detail.put("method", request.getMethod());
        detail.put("path", request.getRequestURI());
        detail.put("query", request.getQueryString());
        detail.put("success", success);
        detail.put("costMs", costMs);
        if (error != null) {
            detail.put("error", truncate(error, 500));
        }
        try {
            JsonNode args = JSON.valueToTree(joinPoint.getArgs());
            mask(args);
            detail.set("args", args);
        } catch (Exception ignored) {
            // 参数无法序列化时只保留请求信息
        }
        String text = detail.toString();
        return truncate(text, 2000);
    }

    private void mask(JsonNode node) {
        if (node == null) {
            return;
        }
        if (node.isArray()) {
            for (JsonNode item : node) {
                mask(item);
            }
            return;
        }
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                if (SENSITIVE_KEYS.contains(entry.getKey())) {
                    ((ObjectNode) node).put(entry.getKey(), "******");
                } else {
                    mask(entry.getValue());
                }
            }
        }
    }

    private String resolveModule(String path) {
        String prefix = "/api/admin/";
        if (!path.startsWith(prefix)) {
            return "admin";
        }
        String rest = path.substring(prefix.length());
        int slash = rest.indexOf('/');
        return slash > 0 ? rest.substring(0, slash) : rest;
    }

    private String resolveTargetId(String path) {
        String[] segments = path.split("/");
        for (int i = segments.length - 1; i >= 0; i--) {
            if (segments[i].matches("\\d+")) {
                return segments[i];
            }
        }
        return null;
    }

    private String resolveIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private HttpServletRequest currentRequest() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? null : attributes.getRequest();
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
