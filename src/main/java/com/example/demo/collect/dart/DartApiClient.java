package com.example.demo.collect.dart;

import com.example.demo.collect.dart.dto.DartListApiResponse;
import com.example.demo.collect.dart.dto.DartListItem;
import com.example.demo.config.DartProperties;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@RequiredArgsConstructor
@Slf4j
public class DartApiClient {

    private static final DateTimeFormatter YYYYMMDD = DateTimeFormatter.BASIC_ISO_DATE;

    private final RestTemplate restTemplate;
    private final DartProperties dartProperties;

    /** 최근 공시 목록(간단) 조회. */
    public List<DartListItem> fetchRecentDisclosures(String corpCode8, int daysBack, int pageCount) {
        if (!dartProperties.enabled()) {
            return Collections.emptyList();
        }
        if (!StringUtils.hasText(dartProperties.apiKey()) || "YOUR_DART_API_KEY".equals(dartProperties.apiKey())) {
            log.warn("DART API 키가 설정되지 않았습니다.");
            return Collections.emptyList();
        }
        if (!StringUtils.hasText(corpCode8)) {
            return Collections.emptyList();
        }
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(Math.max(1, daysBack));
        String bgn = start.format(YYYYMMDD);
        String ed = end.format(YYYYMMDD);

        String base = trimSlash(dartProperties.baseUrl());
        String url = UriComponentsBuilder.fromUriString(base + "/list.json")
                .queryParam("crtfc_key", dartProperties.apiKey())
                .queryParam("corp_code", corpCode8)
                .queryParam("bgn_de", bgn)
                .queryParam("end_de", ed)
                .queryParam("page_no", 1)
                .queryParam("page_count", pageCount)
                .build(true)
                .toUriString();

        try {
            ResponseEntity<DartListApiResponse> response =
                    restTemplate.getForEntity(url, DartListApiResponse.class);
            DartListApiResponse body = response.getBody();
            if (body == null || !body.isOk()) {
                String msg = body != null ? body.message() : "응답 없음";
                log.warn("DART 공시 목록 조회 실패: {}", msg);
                return Collections.emptyList();
            }
            return body.list() != null ? body.list() : Collections.emptyList();
        } catch (Exception e) {
            log.error("DART 공시 목록 조회 중 오류: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private static String trimSlash(String base) {
        if (base == null) {
            return "";
        }
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }
}
