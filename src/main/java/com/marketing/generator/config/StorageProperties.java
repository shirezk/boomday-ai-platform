package com.marketing.generator.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.file")
public class StorageProperties {

    private String uploadDir = "/opt/marketgen-runtime/uploads";

    private String accessPrefix = "/files";

    private String publicBaseUrl = "https://www.boomday.top";
}
