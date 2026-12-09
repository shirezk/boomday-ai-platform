package com.marketing.generator.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String ONLINE_USERS_KEY = "online:users";
    private static final String TOKEN_REVOKED_KEY = "auth:token:revoked:";
    private static final long ONLINE_TTL_SECONDS = 300;

    private final JwtUtil jwtUtil;
    private final com.marketing.generator.mapper.SysUserMapper sysUserMapper;
    private final com.marketing.generator.mapper.SysAdminMapper sysAdminMapper;
    private final StringRedisTemplate stringRedisTemplate;

    public JwtAuthenticationFilter(JwtUtil jwtUtil,
                                   com.marketing.generator.mapper.SysUserMapper sysUserMapper,
                                   com.marketing.generator.mapper.SysAdminMapper sysAdminMapper,
                                   StringRedisTemplate stringRedisTemplate) {
        this.jwtUtil = jwtUtil;
        this.sysUserMapper = sysUserMapper;
        this.sysAdminMapper = sysAdminMapper;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length());
            if (jwtUtil.validate(token)) {
                try {
                    Long userId = jwtUtil.getUserId(token);
                    String role = jwtUtil.getRole(token);
                    if (userId != null && role != null) {
                        // 检查账号状态：普通用户与管理员的禁用都要立即生效
                        if ("USER".equals(role)) {
                            com.marketing.generator.entity.SysUser user = sysUserMapper.selectById(userId);
                            if (user == null || user.getStatus() == null || user.getStatus() == 0) {
                                // 用户不存在或已被禁用，拒绝访问
                                writeUnauthorized(response, "账号已被禁用，请联系管理员");
                                return;
                            }
                            // 改密后写入失效时间点，签发时间早于该时间点的令牌全部失效
                            if (isTokenRevoked(userId, token)) {
                                writeUnauthorized(response, "登录状态已失效，请重新登录");
                                return;
                            }
                        } else if ("ADMIN".equals(role)) {
                            com.marketing.generator.entity.SysAdmin admin = sysAdminMapper.selectById(userId);
                            if (admin == null || admin.getStatus() == null || admin.getStatus() == 0) {
                                writeUnauthorized(response, "管理员账号已被禁用");
                                return;
                            }
                            if (isTokenRevoked(userId, token)) {
                                writeUnauthorized(response, "登录状态已失效，请重新登录");
                                return;
                            }
                        }
                        List<SimpleGrantedAuthority> authorities = new java.util.ArrayList<>();
                        authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
                        // 把 JWT 中的权限码注入 SecurityContext，供管理端接口做服务端校验
                        for (String code : jwtUtil.getPermissions(token)) {
                            if (code != null && !code.isBlank()) {
                                authorities.add(new SimpleGrantedAuthority("PERM_" + code));
                            }
                        }
                        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(userId, null, authorities);
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                        // 记录用户活跃心跳到 Redis ZSET（仅普通用户）
                        if ("USER".equals(role)) {
                            try {
                                long now = System.currentTimeMillis();
                                stringRedisTemplate.opsForZSet().add(ONLINE_USERS_KEY, String.valueOf(userId), now);
                                // 清理5分钟前的过期记录
                                stringRedisTemplate.opsForZSet().removeRangeByScore(ONLINE_USERS_KEY, 0, now - ONLINE_TTL_SECONDS * 1000);
                            } catch (Exception ignored) {
                            }
                        }
                    }
                } catch (Exception ignored) {
                    SecurityContextHolder.clearContext();
                }
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean isTokenRevoked(Long userId, String token) {
        try {
            String revokedAt = stringRedisTemplate.opsForValue().get(TOKEN_REVOKED_KEY + userId);
            if (revokedAt == null) {
                return false;
            }
            java.util.Date issuedAt = jwtUtil.getIssuedAt(token);
            // JWT iat 精确到秒，严格小于失效时间点才判定为旧令牌，避免改密后立即重新登录被误判
            return issuedAt == null || issuedAt.getTime() < Long.parseLong(revokedAt);
        } catch (Exception e) {
            // Redis 异常时不阻断正常访问
            return false;
        }
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        SecurityContextHolder.clearContext();
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"success\":false,\"message\":\"" + message
                + "\",\"data\":null,\"code\":401}");
    }
}
