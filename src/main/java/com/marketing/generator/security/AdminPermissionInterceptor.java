package com.marketing.generator.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理端接口权限校验。
 * 权限码来自 JWT 的 perms 声明，由 JwtAuthenticationFilter 注入为 PERM_ 前缀的 authority。
 * 仅对已配置的模块路径做校验，未覆盖的接口保持原有行为，避免升级过程中误伤。
 */
@Component
public class AdminPermissionInterceptor implements HandlerInterceptor {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private record Rule(String method, String pattern, String permission) {
    }

    /** 规则按声明顺序匹配，先精确后通配。 */
    private static final List<Rule> RULES = List.of(
            // 当前管理员信息与登录相关接口不校验模块权限
            new Rule("GET", "/api/admin/me", null),
            new Rule("*", "/api/admin/totp/**", null),
            new Rule("POST", "/api/admin/login", null),

            // 概览
            new Rule("GET", "/api/admin/dashboard/**", "admin:dashboard:view"),

            // 用户与积分
            new Rule("POST", "/api/admin/users/*/points", "admin:users:recharge"),
            new Rule("GET", "/api/admin/users/*/points", "admin:users:view"),
            new Rule("GET", "/api/admin/users/*/permissions", "admin:users:view"),
            new Rule("PUT", "/api/admin/users/*/permissions", "admin:users:edit"),
            new Rule("GET", "/api/admin/users/*/models", "admin:users:view"),
            new Rule("PUT", "/api/admin/users/*/models", "admin:users:edit"),
            new Rule("GET", "/api/admin/users/**", "admin:users:view"),
            new Rule("POST", "/api/admin/users", "admin:users:create"),
            new Rule("PUT", "/api/admin/users/**", "admin:users:edit"),
            new Rule("PATCH", "/api/admin/users/**", "admin:users:edit"),
            new Rule("DELETE", "/api/admin/users/**", "admin:users:delete"),
            new Rule("GET", "/api/admin/points/**", "admin:users:view"),
            new Rule("GET", "/api/admin/permissions/**", "admin:roles:view"),
            new Rule("POST", "/api/admin/permissions", "admin:roles:create"),
            new Rule("PUT", "/api/admin/permissions/**", "admin:roles:perm"),
            new Rule("DELETE", "/api/admin/permissions/**", "admin:roles:delete"),

            // 管理员与角色
            new Rule("GET", "/api/admin/admins/**", "admin:admins:view"),
            new Rule("POST", "/api/admin/admins", "admin:admins:create"),
            new Rule("PUT", "/api/admin/admins/*/roles", "admin:admins:role"),
            new Rule("GET", "/api/admin/admins/*/roles", "admin:admins:view"),
            new Rule("PUT", "/api/admin/admins/**", "admin:admins:edit"),
            new Rule("PATCH", "/api/admin/admins/**", "admin:admins:edit"),
            new Rule("DELETE", "/api/admin/admins/**", "admin:admins:delete"),
            new Rule("GET", "/api/admin/roles/**", "admin:roles:view"),
            new Rule("POST", "/api/admin/roles", "admin:roles:create"),
            new Rule("PUT", "/api/admin/roles/*/permissions", "admin:roles:perm"),
            new Rule("GET", "/api/admin/roles/*/permissions", "admin:roles:view"),
            new Rule("PUT", "/api/admin/roles/**", "admin:roles:edit"),
            new Rule("DELETE", "/api/admin/roles/**", "admin:roles:delete"),

            // AI 配置
            new Rule("GET", "/api/admin/api-keys/**", "admin:apiKeys:view"),
            new Rule("POST", "/api/admin/api-keys", "admin:apiKeys:create"),
            new Rule("PUT", "/api/admin/api-keys/**", "admin:apiKeys:edit"),
            new Rule("PATCH", "/api/admin/api-keys/**", "admin:apiKeys:edit"),
            new Rule("DELETE", "/api/admin/api-keys/**", "admin:apiKeys:delete"),
            new Rule("GET", "/api/admin/prompts/**", "admin:prompts:view"),
            new Rule("POST", "/api/admin/prompts", "admin:prompts:create"),
            new Rule("POST", "/api/admin/prompts/**", "admin:prompts:edit"),
            new Rule("PUT", "/api/admin/prompts/**", "admin:prompts:edit"),
            new Rule("PATCH", "/api/admin/prompts/**", "admin:prompts:edit"),
            new Rule("DELETE", "/api/admin/prompts/**", "admin:prompts:delete"),
            new Rule("GET", "/api/admin/prompt-experiments/**", "admin:prompts:view"),
            new Rule("POST", "/api/admin/prompt-experiments/**", "admin:prompts:edit"),
            new Rule("PUT", "/api/admin/prompt-experiments/**", "admin:prompts:edit"),
            new Rule("GET", "/api/admin/channels/**", "admin:channel:view"),
            new Rule("POST", "/api/admin/channels/**", "admin:channel:edit"),
            new Rule("PUT", "/api/admin/channels/**", "admin:channel:edit"),
            new Rule("PATCH", "/api/admin/channels/**", "admin:channel:edit"),
            new Rule("DELETE", "/api/admin/channels/**", "admin:channel:edit"),
            new Rule("GET", "/api/admin/llm-models/**", "admin:llmModels:view"),
            new Rule("POST", "/api/admin/llm-models", "admin:llmModels:create"),
            new Rule("POST", "/api/admin/llm-models/**", "admin:llmModels:health"),
            new Rule("PUT", "/api/admin/llm-models/**", "admin:llmModels:edit"),
            new Rule("PATCH", "/api/admin/llm-models/**", "admin:llmModels:edit"),
            new Rule("DELETE", "/api/admin/llm-models/**", "admin:llmModels:delete"),
            new Rule("GET", "/api/admin/mail-configs/**", "admin:mailConfigs:view"),
            new Rule("POST", "/api/admin/mail-configs/**", "admin:mailConfigs:edit"),
            new Rule("PUT", "/api/admin/mail-configs/**", "admin:mailConfigs:edit"),
            new Rule("DELETE", "/api/admin/mail-configs/**", "admin:mailConfigs:edit"),
            new Rule("GET", "/api/admin/voice/**", "admin:voice:view"),
            new Rule("POST", "/api/admin/voice/**", "admin:voice:edit"),
            new Rule("PUT", "/api/admin/voice/**", "admin:voice:edit"),
            new Rule("DELETE", "/api/admin/voice/**", "admin:voice:edit"),
            new Rule("GET", "/api/admin/mcp/**", "admin:mcp:view"),
            new Rule("POST", "/api/admin/mcp/**", "admin:mcp:edit"),
            new Rule("PUT", "/api/admin/mcp/**", "admin:mcp:edit"),
            new Rule("GET", "/api/admin/kb/**", "admin:chatbot:kb"),

            // 内容
            new Rule("GET", "/api/admin/cases/**", "admin:cases:view"),
            new Rule("GET", "/api/admin/cases-cms/**", "admin:cases:view"),
            new Rule("POST", "/api/admin/cases/**", "admin:cases:create"),
            new Rule("POST", "/api/admin/cases-cms/**", "admin:cases:create"),
            new Rule("PUT", "/api/admin/cases/**", "admin:cases:edit"),
            new Rule("PUT", "/api/admin/cases-cms/**", "admin:cases:edit"),
            new Rule("DELETE", "/api/admin/cases/**", "admin:cases:delete"),
            new Rule("DELETE", "/api/admin/cases-cms/**", "admin:cases:delete"),
            new Rule("GET", "/api/admin/tasks/export", "admin:tasks:manage"),
            new Rule("GET", "/api/admin/tasks/**", "admin:tasks:view"),
            new Rule("POST", "/api/admin/tasks/**", "admin:tasks:manage"),
            new Rule("GET", "/api/admin/audit/**", "admin:audit:view"),
            new Rule("POST", "/api/admin/audit/**", "admin:audit:handle"),
            new Rule("PUT", "/api/admin/audit/**", "admin:audit:handle"),
            new Rule("PATCH", "/api/admin/audit/**", "admin:audit:handle"),
            new Rule("DELETE", "/api/admin/audit/**", "admin:audit:handle"),
            new Rule("GET", "/api/admin/publish/**", "admin:publish:view"),
            new Rule("POST", "/api/admin/publish/**", "admin:publish:handle"),
            new Rule("GET", "/api/admin/content-safety/**", "admin:safety:view"),
            new Rule("POST", "/api/admin/content-safety/**", "admin:safety:edit"),
            new Rule("PUT", "/api/admin/content-safety/**", "admin:safety:edit"),
            new Rule("PATCH", "/api/admin/content-safety/**", "admin:safety:edit"),
            new Rule("DELETE", "/api/admin/content-safety/**", "admin:safety:edit"),

            // 商业化
            new Rule("GET", "/api/admin/membership/**", "admin:membership:view"),
            new Rule("POST", "/api/admin/membership/**", "admin:membership:edit"),
            new Rule("PUT", "/api/admin/membership/**", "admin:membership:edit"),
            new Rule("PATCH", "/api/admin/membership/**", "admin:membership:edit"),
            new Rule("DELETE", "/api/admin/membership/**", "admin:membership:edit"),
            new Rule("GET", "/api/admin/finance/export", "admin:finance:export"),
            new Rule("GET", "/api/admin/finance/**", "admin:finance:view"),
            new Rule("GET", "/api/admin/billing/**", "admin:finance:view"),
            new Rule("PUT", "/api/admin/billing/**", "admin:finance:view"),
            new Rule("GET", "/api/admin/payment-config/**", "admin:payment:view"),
            new Rule("POST", "/api/admin/payment-config/**", "admin:payment:edit"),
            new Rule("PUT", "/api/admin/payment-config/**", "admin:payment:edit"),
            new Rule("GET", "/api/admin/feature-points/**", "admin:points:view"),
            new Rule("POST", "/api/admin/feature-points/**", "admin:points:edit"),
            new Rule("PUT", "/api/admin/feature-points/**", "admin:points:edit"),
            new Rule("DELETE", "/api/admin/feature-points/**", "admin:points:edit"),
            new Rule("GET", "/api/admin/market/**", "admin:market:view"),
            new Rule("POST", "/api/admin/market/**", "admin:market:edit"),
            new Rule("PUT", "/api/admin/market/**", "admin:market:edit"),
            new Rule("PATCH", "/api/admin/market/**", "admin:market:edit"),
            new Rule("DELETE", "/api/admin/market/**", "admin:market:edit"),
            new Rule("GET", "/api/admin/invoices/**", "admin:finance:view"),
            new Rule("POST", "/api/admin/invoices/**", "admin:finance:invoice"),
            new Rule("PUT", "/api/admin/invoices/**", "admin:finance:invoice"),

            // 工单
            new Rule("GET", "/api/admin/tickets/**", "admin:support:view"),
            new Rule("POST", "/api/admin/tickets/**", "admin:support:handle"),
            new Rule("PUT", "/api/admin/tickets/**", "admin:support:handle"),

            // 一站式工作流模板治理
            new Rule("GET", "/api/admin/workflow-agent/**", "admin:workflow:view"),
            new Rule("POST", "/api/admin/workflow-agent/**", "admin:workflow:edit"),
            new Rule("PUT", "/api/admin/workflow-agent/**", "admin:workflow:edit"),

            // 系统
            new Rule("GET", "/api/admin/monitor/**", "admin:monitor:view"),
            new Rule("GET", "/api/admin/alerts/**", "admin:alerts:view"),
            new Rule("POST", "/api/admin/alerts/**", "admin:alerts:handle"),
            new Rule("PUT", "/api/admin/alerts/**", "admin:alerts:handle"),
            new Rule("GET", "/api/admin/queue/**", "admin:queue:view"),
            new Rule("POST", "/api/admin/queue/**", "admin:queue:handle"),
            new Rule("GET", "/api/admin/logs/**", "admin:logs:view"),
            new Rule("GET", "/api/admin/config/**", "admin:config:view"),
            new Rule("PUT", "/api/admin/config/**", "admin:config:edit")
    );

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/admin/")) {
            return true;
        }
        String method = request.getMethod();
        String required = null;
        for (Rule rule : RULES) {
            if (!"*".equals(rule.method()) && !rule.method().equalsIgnoreCase(method)) {
                continue;
            }
            if (MATCHER.match(rule.pattern(), path)) {
                required = rule.permission();
                break;
            }
        }
        if (required == null) {
            return true;
        }
        if (hasPermission(required)) {
            return true;
        }
        writeForbidden(response, required);
        return false;
    }

    private boolean hasPermission(String required) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        Set<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        return authorities.contains("PERM_" + required);
    }

    private void writeForbidden(HttpServletResponse response, String permission) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"success\":false,\"message\":\"无权限执行该操作（缺少 "
                + permission + "）\",\"data\":null,\"code\":403}");
    }
}
