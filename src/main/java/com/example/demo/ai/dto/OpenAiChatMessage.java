package com.example.demo.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record OpenAiChatMessage(
        @JsonProperty("role") String role,
        @JsonProperty("content") String content) {
}
