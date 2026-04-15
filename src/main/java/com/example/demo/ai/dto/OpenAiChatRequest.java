package com.example.demo.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record OpenAiChatRequest(
        @JsonProperty("model") String model,
        @JsonProperty("messages") List<OpenAiChatMessage> messages,
        @JsonProperty("temperature") Double temperature) {
}
