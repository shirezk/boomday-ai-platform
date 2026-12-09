package com.marketing.generator.security;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.service.PermissionService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.List;

@Aspect
@Component
public class PermissionAspect {

    private final PermissionService permissionService;

    public PermissionAspect(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Around("@annotation(requirePermission)")
    public Object checkPermission(ProceedingJoinPoint joinPoint, RequirePermission requirePermission) throws Throwable {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        List<String> userCodes = permissionService.getPermissionCodesByUserId(userId);
        String[] required = requirePermission.value();
        boolean permitted = false;
        for (String code : required) {
            if (userCodes.contains(code)) {
                permitted = true;
                break;
            }
        }
        if (!permitted) {
            throw new BusinessException(403, "无权限访问该功能");
        }
        return joinPoint.proceed();
    }
}
