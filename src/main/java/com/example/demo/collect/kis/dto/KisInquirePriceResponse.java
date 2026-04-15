package com.example.demo.collect.kis.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record KisInquirePriceResponse(
        @JsonProperty("rt_cd") String rtCd,
        @JsonProperty("msg_cd") String msgCd,
        @JsonProperty("msg1") String msg1,
        @JsonProperty("output") KisPriceOutput output) {

    public boolean isOk() {
        return "0".equals(rtCd);
    }
}
