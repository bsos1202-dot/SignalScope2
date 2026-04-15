package com.example.demo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.dart")
public record DartProperties(
        boolean enabled,
        String baseUrl,
        String apiKey) {
}
