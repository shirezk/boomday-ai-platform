package com.marketing.generator.config;

import com.marketing.generator.security.AdminPermissionInterceptor;
import com.marketing.generator.security.ExperienceQuotaInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Paths;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final StorageProperties storageProperties;
    private final ExperienceQuotaInterceptor experienceQuotaInterceptor;
    private final AdminPermissionInterceptor adminPermissionInterceptor;

    public WebMvcConfig(StorageProperties storageProperties,
                        ExperienceQuotaInterceptor experienceQuotaInterceptor,
                        AdminPermissionInterceptor adminPermissionInterceptor) {
        this.storageProperties = storageProperties;
        this.experienceQuotaInterceptor = experienceQuotaInterceptor;
        this.adminPermissionInterceptor = adminPermissionInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(experienceQuotaInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(adminPermissionInterceptor).addPathPatterns("/api/admin/**");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String prefix = storageProperties.getAccessPrefix();
        if (prefix == null || prefix.isBlank()) {
            prefix = "/files";
        }
        String pattern = prefix.endsWith("/") ? prefix + "**" : prefix + "/**";
        String location = Paths.get(storageProperties.getUploadDir())
                .toAbsolutePath().toUri().toString();
        registry.addResourceHandler(pattern)
                .addResourceLocations(location);
    }
}
