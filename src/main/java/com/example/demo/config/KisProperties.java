package com.example.demo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kis")
public record KisProperties(
        boolean enabled,
        String baseUrl,
        String appKey,
        String appSecret) {
}
