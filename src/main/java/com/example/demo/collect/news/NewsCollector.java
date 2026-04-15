package com.example.demo.collect.news;

import com.example.demo.config.NewsProperties;
import java.io.ByteArrayInputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.parser.Parser;
import org.jsoup.select.Elements;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

@Service
@RequiredArgsConstructor
@Slf4j
public class NewsCollector {

    private final RestTemplate restTemplate;
    private final NewsProperties newsProperties;

    /** 구글 뉴스 RSS + 네이버 뉴스 검색에서 헤드라인을 수집합니다. */
    public List<String> collectHeadlines(String stockName) {
        int max = Math.max(1, newsProperties.maxHeadlines());
        Set<String> dedupe = new LinkedHashSet<>();
        if (newsProperties.googleEnabled()) {
            collectGoogleRss(stockName, dedupe, max);
        }
        if (newsProperties.naverEnabled()) {
            collectNaverNews(stockName, dedupe, max);
        }
        return dedupe.stream().limit(max).toList();
    }

    private void collectGoogleRss(String stockName, Set<String> out, int max) {
        try {
            String q = URLEncoder.encode("\"" + stockName + "\" 주가 OR 실적 OR 공시", StandardCharsets.UTF_8);
            String url = "https://news.google.com/rss/search?q=" + q + "&hl=ko&gl=KR&ceid=KR:ko";
            byte[] xmlBytes = fetchBytes(url);
            if (xmlBytes == null || xmlBytes.length == 0) {
                log.warn("구글 뉴스 RSS 응답이 비어 있습니다.");
                return;
            }
            Document doc = Jsoup.parse(new String(xmlBytes, StandardCharsets.UTF_8), "", Parser.xmlParser());
            Elements titles = doc.select("item > title");
            for (var el : titles) {
                log.info("[구글 뉴스] {}", el.text());
                String t = normalizeTitle(el.text());
                if (isRelevantHeadline(t, stockName)) {
                    out.add(t);
                }
                if (out.size() >= max) {
                    break;
                }
            }
            if(titles.isEmpty()) {
                log.info("[구글 뉴스] 뉴스 수집 실패");
            }
        } catch (Exception e) {
            log.error("구글 뉴스 RSS 수집 실패: {}", e.getMessage());
        }
    }

    private void collectNaverNews(String stockName, Set<String> out, int max) {
        try {
            String q = URLEncoder.encode("\"" + stockName + "\" 주가", StandardCharsets.UTF_8);
            String url = "https://search.naver.com/search.naver?where=news&query=" + q;
            byte[] htmlBytes = fetchBytes(url);
            if (htmlBytes == null || htmlBytes.length == 0) {
                log.warn("네이버 뉴스 HTML 응답이 비어 있습니다.");
                return;
            }
            // Jsoup가 meta/content-type을 참고해 charset을 자동 감지하도록 바이트 그대로 전달합니다.
            Document doc = Jsoup.parse(new ByteArrayInputStream(htmlBytes), null, url);
            Elements candidates = doc.select("a.news_tit, .news_area a.news_tit, a[href*='news.naver.com'], a[href*='n.news.naver.com']");
            for (var el : candidates) {
                log.info("[네이버 뉴스] {}", el.text());
                String href = el.attr("href");
                if (!StringUtils.hasText(href)) {
                    continue;
                }
                String t = normalizeTitle(el.text());
                if (t.length() < 6) {
                    continue;
                }
                if (!isRelevantHeadline(t, stockName)) {
                    continue;
                }
                out.add(t);
                if (out.size() >= max * 3L) {
                    break;
                }
            }
            if(candidates.isEmpty()) {
                log.info("[네이버 뉴스] 뉴스 수집 실패");
            }
        } catch (Exception e) {
            log.error("네이버 뉴스 수집 실패: {}", e.getMessage());
        }
    }

    private byte[] fetchBytes(String url) {
        String ua = StringUtils.hasText(newsProperties.userAgent())
                ? newsProperties.userAgent()
                : "Mozilla/5.0 (compatible; DemoBot/1.0)";
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.USER_AGENT, ua);
        ResponseEntity<byte[]> response =
                restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(headers), byte[].class);
        return response.getBody();
    }

    private String normalizeTitle(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        return raw.replace('\u00A0', ' ')
                .replaceAll("\\s+", " ")
                .replace("&#39;", "'")
                .replace("&quot;", "\"")
                .strip();
    }

    private boolean isRelevantHeadline(String title, String stockName) {
        if (!StringUtils.hasText(title)) {
            return false;
        }
        if (!StringUtils.hasText(stockName)) {
            return true;
        }
        // 종목명이 본문에 없는 잡음을 줄여 검색 정확도를 높입니다.
        return title.contains(stockName);
    }
}
