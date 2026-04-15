package com.example.demo.collect.dart.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record DartListItem(
        @JsonProperty("corp_name") String corpName,
        @JsonProperty("report_nm") String reportNm,
        @JsonProperty("rcept_dt") String rceptDt,
        @JsonProperty("flr_nm") String flrNm) {
}
