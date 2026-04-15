package com.example.demo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.news")
public record NewsProperties(
        boolean googleEnabled,
        boolean naverEnabled,
        int maxHeadlines,
        String userAgent) {
}
