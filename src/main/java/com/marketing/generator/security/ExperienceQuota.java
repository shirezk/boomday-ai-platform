package com.marketing.generator.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记高成本生成接口，用于体验模式每日限次。
 * value 取 text / image / video，与 {@code ExperienceModeService} 的类别一致。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ExperienceQuota {

    String value();
}
