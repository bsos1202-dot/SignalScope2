package com.example.demo.collect.kis;

import com.example.demo.collect.kis.dto.KisInquirePriceResponse;
import com.example.demo.collect.kis.dto.KisOAuthTokenResponse;
import com.example.demo.collect.kis.dto.KisPriceOutput;
import com.example.demo.config.KisProperties;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@RequiredArgsConstructor
@Slf4j
public class KisApiClient {

    private final RestTemplate restTemplate;
    private final KisProperties kisProperties;

    private final AtomicReference<String> cachedToken = new AtomicReference<>();
    private final AtomicLong tokenExpiryEpochMs = new AtomicLong(0L);

    /** KIS 국내 주식 현재가 스냅샷 (실패 시 empty). */
    public Optional<KisPriceOutput> fetchDomesticPrice(String stockCode6) {
        if (!kisProperties.enabled()) {
            log.info("KIS 연동이 비활성화되어 있습니다.");
            return Optional.empty();
        }
        if (!StringUtils.hasText(kisProperties.appKey()) || "YOUR_KIS_APP_KEY".equals(kisProperties.appKey())) {
            log.warn("KIS 앱키가 설정되지 않았습니다. 환경변수 KIS_APP_KEY 를 확인하세요.");
            return Optional.empty();
        }
        String token;
        try {
            token = getAccessToken();
        } catch (Exception e) {
            log.error("KIS 토큰 발급 실패: {}", e.getMessage());
            return Optional.empty();
        }
        String base = trimTrailingSlash(kisProperties.baseUrl());
        String url = UriComponentsBuilder.fromUriString(base + "/uapi/domestic-stock/v1/quotations/inquire-price")
                .queryParam("FID_COND_MRKT_DIV_CODE", "J")
                .queryParam("FID_INPUT_ISCD", stockCode6)
                .build(true)
                .toUriString();

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.set("appkey", kisProperties.appKey());
        headers.set("appsecret", kisProperties.appSecret());
        headers.set("tr_id", "FHKST01010100");
        headers.set("custtype", "P");
        headers.setAccept(java.util.List.of(MediaType.APPLICATION_JSON));

        try {
            ResponseEntity<KisInquirePriceResponse> response =
                    restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(headers), KisInquirePriceResponse.class);
            KisInquirePriceResponse body = response.getBody();
            if (body == null || !body.isOk() || body.output() == null) {
                String msg = body != null ? body.msg1() : "응답 없음";
                log.warn("KIS 시세 조회 실패: {}", msg);
                return Optional.empty();
            }
            log.info("[KIS] 시세 조회 성공: {}", body.output());
            return Optional.of(body.output());
        } catch (Exception e) {
            log.error("KIS 시세 조회 중 오류: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private String getAccessToken() {
        long now = System.currentTimeMillis();
        String existing = cachedToken.get();
        if (existing != null && now < tokenExpiryEpochMs.get() - 60_000L) {
            return existing;
        }
        String base = trimTrailingSlash(kisProperties.baseUrl());
        String url = base + "/oauth2/tokenP";

        Map<String, String> bodyMap = new LinkedHashMap<>();
        bodyMap.put("grant_type", "client_credentials");
        bodyMap.put("appkey", kisProperties.appKey());
        bodyMap.put("appsecret", kisProperties.appSecret());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(java.util.List.of(MediaType.APPLICATION_JSON));

        HttpEntity<Map<String, String>> entity = new HttpEntity<>(bodyMap, headers);
        // 요청 원문(키 포함)을 로그로 남겨 403 원인 추적에 활용합니다.
        log.info("[KIS] 토큰 발급 요청 URL: {}", url);
        log.info("[KIS] 토큰 발급 요청 헤더: {}", headers);
        log.info("[KIS] 토큰 발급 요청 바디(키 포함): {}", bodyMap);

        try {
            ResponseEntity<KisOAuthTokenResponse> response =
                    restTemplate.exchange(url, HttpMethod.POST, entity, KisOAuthTokenResponse.class);
            KisOAuthTokenResponse body = response.getBody();
            if (body == null || !StringUtils.hasText(body.accessToken())) {
                throw new IllegalStateException("토큰 응답이 비어 있습니다.");
            }
            long ttlMs = (body.expiresIn() != null ? body.expiresIn() : 86400L) * 1000L;
            cachedToken.set(body.accessToken());
            tokenExpiryEpochMs.set(now + ttlMs);
            log.info("KIS 액세스 토큰을 갱신했습니다.");
            return body.accessToken();
        } catch (HttpStatusCodeException e) {
            String responseBody = e.getResponseBodyAsString();
            log.error("[KIS] 토큰 발급 HTTP 오류: status={}, body={}", e.getStatusCode(), responseBody);
            throw e;
        }
    }

    private static String trimTrailingSlash(String base) {
        if (base == null) {
            return "";
        }
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }
}
