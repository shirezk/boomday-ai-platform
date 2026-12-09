package com.marketing.generator.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口限流注解：按登录用户（未登录时按客户端 IP）在时间窗口内限制调用次数。
 * Redis 不可用时放行，避免限流组件故障拖垮主流程。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /** 限流分组名称，用于区分不同接口的计数 key */
    String name();

    /** 窗口内允许的最大请求数 */
    int limit() default 30;

    /** 窗口长度（秒） */
    int windowSeconds() default 60;
}
