package com.example.demo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.openai")
public record OpenAiProperties(
        boolean enabled,
        String baseUrl,
        String apiKey,
        String model) {
}
