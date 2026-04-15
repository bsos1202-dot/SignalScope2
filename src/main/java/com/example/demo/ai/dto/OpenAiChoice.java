package com.example.demo.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record OpenAiChoice(
        @JsonProperty("message") OpenAiChatMessage message) {
}
