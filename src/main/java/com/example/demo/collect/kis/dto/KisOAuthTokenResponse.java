package com.example.demo.collect.kis.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record KisOAuthTokenResponse(
        @JsonProperty("access_token") String accessToken,
        @JsonProperty("token_type") String tokenType,
        @JsonProperty("expires_in") Long expiresIn) {
}
