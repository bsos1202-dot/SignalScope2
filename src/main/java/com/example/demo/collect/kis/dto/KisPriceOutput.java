package com.example.demo.collect.kis.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record KisPriceOutput(
        @JsonProperty("stck_prpr") String stckPrpr,
        @JsonProperty("prdy_vrss") String prdyVrss,
        @JsonProperty("prdy_ctrt") String prdyCtrt,
        @JsonProperty("acml_vol") String acmlVol,
        @JsonProperty("hts_kor_isnm") String htsKorIsnm) {
}
