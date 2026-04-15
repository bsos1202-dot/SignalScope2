package com.example.demo.stock.search;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 상장 종목 한 건 (6자리 종목코드 기준).
 */
public record StockInfo(
        @JsonProperty("code6Digits") String code6Digits,
        @JsonProperty("name") String name,
        @JsonProperty("market") String market) {
}
