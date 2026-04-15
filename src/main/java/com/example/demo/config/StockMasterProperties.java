package com.example.demo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.stock-master")
public record StockMasterProperties(
        String kospiZipUrl,
        String kosdaqZipUrl,
        String cacheFilePath,
        String csvCharset) {
}
