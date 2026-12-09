package com.marketing.generator.security;

import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.service.ExperienceModeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 体验模式限次拦截器：请求进入时只校验额度，执行成功后才计数。
 * 这样参数校验失败、权限不足或模型报错都不会占用当天体验次数。
 */
@Component
public class ExperienceQuotaInterceptor implements HandlerInterceptor {

    private static final String ATTR_CATEGORY = ExperienceQuotaInterceptor.class.getName() + ".category";
    private static final String ATTR_USER_ID = ExperienceQuotaInterceptor.class.getName() + ".userId";

    private final ExperienceModeService experienceModeService;

    public ExperienceQuotaInterceptor(ExperienceModeService experienceModeService) {
        this.experienceModeService = experienceModeService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        ExperienceQuota quota = handlerMethod.getMethodAnnotation(ExperienceQuota.class);
        if (quota == null) {
            return true;
        }
        Long userId = SecurityUtil.currentUserId();
        if (userId != null) {
            experienceModeService.check(userId, quota.value());
            request.setAttribute(ATTR_CATEGORY, quota.value());
            request.setAttribute(ATTR_USER_ID, userId);
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        Object category = request.getAttribute(ATTR_CATEGORY);
        Object userId = request.getAttribute(ATTR_USER_ID);
        if (!(category instanceof String) || !(userId instanceof Long)) {
            return;
        }
        // 仅成功响应计数；4xx/5xx 与异常请求不消耗体验额度
        if (ex != null || response.getStatus() >= 400) {
            return;
        }
        experienceModeService.count((Long) userId, (String) category);
    }
}
