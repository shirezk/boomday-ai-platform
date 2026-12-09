package com.marketing.generator.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.third-party")
public class HttpClientConfig {

    private int connectTimeout;

    private int readTimeout;

    private int maxRetry;
}
