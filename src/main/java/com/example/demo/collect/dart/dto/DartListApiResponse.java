package com.example.demo.collect.dart.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record DartListApiResponse(
        @JsonProperty("status") String status,
        @JsonProperty("message") String message,
        @JsonProperty("list") List<DartListItem> list) {

    public boolean isOk() {
        return "000".equals(status);
    }
}
