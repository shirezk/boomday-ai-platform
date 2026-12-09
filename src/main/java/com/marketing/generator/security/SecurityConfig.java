package com.marketing.generator.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtUtil jwtUtil;
    private final com.marketing.generator.mapper.SysUserMapper sysUserMapper;
    private final com.marketing.generator.mapper.SysAdminMapper sysAdminMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final String allowedOrigins;

    public SecurityConfig(JwtUtil jwtUtil,
                          com.marketing.generator.mapper.SysUserMapper sysUserMapper,
                          com.marketing.generator.mapper.SysAdminMapper sysAdminMapper,
                          StringRedisTemplate stringRedisTemplate,
                          @org.springframework.beans.factory.annotation.Value("${app.cors.allowed-origins:}") String allowedOrigins) {
        this.jwtUtil = jwtUtil;
        this.sysUserMapper = sysUserMapper;
        this.sysAdminMapper = sysAdminMapper;
        this.stringRedisTemplate = stringRedisTemplate;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**",
                                "/actuator/health",
                                "/actuator/health/**",
                                "/actuator/info",
                                "/actuator/prometheus",
                                "/api/admin/login",
                                "/api/admin/totp/verify",
                                "/api/admin/totp/bind-and-login",
                                "/api/admin/totp/setup",
                                "/api/user/login",
                                "/api/user/refresh",
                                "/api/user/register",
                                "/api/user/send-code",
                                "/api/user/forgot-password",
                                "/api/user/reset-password",
                                "/api/user/mfa/verify",
                                "/api/attribution/events",
                                "/api/alipay/notify",
                                "/api/files/signed",
                                "/files/**"
                        ).permitAll()
                        // 公开只读内容：任务市场列表、应用市场、案例、帮助中心与全局搜索允许游客浏览
                        .requestMatchers(org.springframework.http.HttpMethod.GET,
                                "/api/user/tasks-market/list",
                                "/api/market/**",
                                "/api/showcases/**",
                                "/api/help/**",
                                "/api/search",
                                "/api/workflows/agent/catalog",
                                "/api/workflows/agent/catalog/**")
                        .permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.POST,
                                "/api/user/tasks-market/breakdown",
                                "/api/help/search")
                        .permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/user/**").hasRole("USER")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(new JwtAuthenticationFilter(jwtUtil, sysUserMapper, sysAdminMapper, stringRedisTemplate), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> allowedOriginPatterns = new ArrayList<>();
        if (allowedOrigins != null && !allowedOrigins.isBlank()) {
            Arrays.stream(allowedOrigins.split(","))
                    .map(String::trim)
                    .filter(origin -> !origin.isEmpty())
                    .forEach(allowedOriginPatterns::add);
        }
        String extraOrigins = System.getenv("CORS_ALLOWED_ORIGINS");
        if (extraOrigins != null && !extraOrigins.isBlank()) {
            Arrays.stream(extraOrigins.split(","))
                    .map(String::trim)
                    .filter(origin -> !origin.isEmpty())
                    .forEach(allowedOriginPatterns::add);
        }
        if (allowedOriginPatterns.isEmpty()) {
            allowedOriginPatterns.addAll(List.of("http://localhost:*", "http://127.0.0.1:*"));
        }
        configuration.setAllowedOriginPatterns(allowedOriginPatterns);
        configuration.setAllowedMethods(List.of(
                "GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"
        ));
        configuration.setAllowedHeaders(List.of(
                "Authorization", "Content-Type"
        ));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
