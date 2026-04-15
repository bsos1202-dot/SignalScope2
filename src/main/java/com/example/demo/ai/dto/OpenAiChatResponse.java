package com.example.demo.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record OpenAiChatResponse(
        @JsonProperty("choices") List<OpenAiChoice> choices) {
}
