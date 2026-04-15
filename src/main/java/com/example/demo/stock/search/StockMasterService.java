package com.example.demo.stock.search;

import com.example.demo.config.StockMasterProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

@Service
@RequiredArgsConstructor
@Slf4j
public class StockMasterService {

    private final StockMasterProperties stockMasterProperties;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    private final AtomicReference<List<StockInfo>> cache = new AtomicReference<>(List.of());

    public List<StockInfo> getAllStocks() {
        return cache.get();
    }

    public Optional<StockInfo> findByCode6(String code6) {
        if (!StringUtils.hasText(code6)) {
            return Optional.empty();
        }
        String normalized = normalizeCode6(code6);
        return cache.get().stream().filter(s -> s.code6Digits().equals(normalized)).findFirst();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        log.info("애플리케이션 기동: 종목 마스터 초기 로드를 시도합니다.");
        boolean loaded = loadFromCacheFile();
        if (!loaded) {
            loadSeedFromClasspath();
        }
        refreshFromNetworkBestEffort();
    }

    /** 매일 06:00 (서울) 네트워크에서 마스터를 갱신합니다. */
    @Scheduled(cron = "0 0 6 * * *", zone = "Asia/Seoul")
    public void scheduledRefresh() {
        log.info("스케줄: 종목 마스터 네트워크 갱신을 시작합니다.");
        refreshFromNetworkBestEffort();
    }

    /** 수동 갱신용 (필요 시 컨트롤러에서 호출 가능). */
    public void refreshFromNetworkBestEffort() {
        String kospiZip = stockMasterProperties.kospiZipUrl();
        String kosdaqZip = stockMasterProperties.kosdaqZipUrl();
        if (!StringUtils.hasText(kospiZip) && !StringUtils.hasText(kosdaqZip)) {
            log.warn("KOSPI/KOSDAQ ZIP URL이 비어 있습니다. 환경변수 APP_STOCK_MASTER_KOSPI_ZIP_URL / "
                    + "APP_STOCK_MASTER_KOSDAQ_ZIP_URL 를 설정하거나 시드·캐시만 사용합니다.");
            return;
        }
        Charset charset = resolveCharset();
        Map<String, StockInfo> merged = new LinkedHashMap<>();
        try {
            if (StringUtils.hasText(kospiZip)) {
                mergeZip(kospiZip, "KOSPI", charset, merged);
            }
            if (StringUtils.hasText(kosdaqZip)) {
                mergeZip(kosdaqZip, "KOSDAQ", charset, merged);
            }
            if (merged.isEmpty()) {
                log.warn("ZIP에서 유효한 종목 행을 찾지 못했습니다. 기존 캐시를 유지합니다.");
                return;
            }
            List<StockInfo> sorted = merged.values().stream()
                    .sorted(Comparator.comparing(StockInfo::market).thenComparing(StockInfo::code6Digits))
                    .collect(Collectors.toList());
            writeCacheFile(sorted);
            cache.set(sorted);
            log.info("종목 마스터 네트워크 갱신 완료: {}건", sorted.size());
        } catch (Exception e) {
            log.error("종목 마스터 네트워크 갱신 실패: {}", e.getMessage(), e);
        }
    }

    private void mergeZip(String url, String market, Charset charset, Map<String, StockInfo> merged) throws Exception {
        log.info("ZIP 다운로드 및 파싱: market={}, url={}", market, url);
        ResponseEntity<byte[]> response = restTemplate.exchange(url, HttpMethod.GET, null, byte[].class);
        byte[] body = response.getBody();
        if (body == null || body.length == 0) {
            throw new IllegalStateException("ZIP 응답 본문이 비어 있습니다.");
        }
        try (ZipInputStream zis = new ZipInputStream(new java.io.ByteArrayInputStream(body))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName().toLowerCase(Locale.ROOT);
                if (!name.endsWith(".csv") && !name.endsWith(".txt")) {
                    continue;
                }
                byte[] entryBytes = zis.readAllBytes();
                List<StockInfo> rows = parseCsv(new ByteArrayInputStream(entryBytes), market, charset);
                for (StockInfo row : rows) {
                    merged.putIfAbsent(row.code6Digits(), row);
                }
            }
        }
    }

    private List<StockInfo> parseCsv(InputStream in, String market, Charset charset) throws Exception {
        List<StockInfo> out = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, charset))) {
            CSVParser parser = CSVFormat.DEFAULT.builder()
                    .setIgnoreEmptyLines(true)
                    .setTrim(true)
                    .setHeader()
                    .setSkipHeaderRecord(true)
                    .get()
                    .parse(reader);
            Map<String, Integer> headerIndex = buildHeaderIndex(parser.getHeaderNames());
            Integer codeIdx = findColumn(headerIndex, "종목코드", "코드", "symbol", "code");
            Integer nameIdx = findColumn(headerIndex, "종목명", "한글명", "name", "종목");
            if (codeIdx == null || nameIdx == null) {
                log.warn("CSV 헤더에서 종목코드/종목명 컬럼을 찾지 못했습니다. 헤더={}", headerIndex.keySet());
                return out;
            }
            for (CSVRecord record : parser) {
                String code = normalizeCode6(record.get(codeIdx));
                String name = record.get(nameIdx);
                if (!StringUtils.hasText(code) || !StringUtils.hasText(name)) {
                    continue;
                }
                String cleanName = name.strip();
                if (cleanName.isEmpty()) {
                    continue;
                }
                out.add(new StockInfo(code, cleanName, market));
            }
        }
        return out;
    }

    private Map<String, Integer> buildHeaderIndex(List<String> headerNames) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < headerNames.size(); i++) {
            String key = headerNames.get(i) == null ? "" : headerNames.get(i).strip();
            if (StringUtils.hasText(key)) {
                map.put(key, i);
            }
        }
        return map;
    }

    private Integer findColumn(Map<String, Integer> headerIndex, String... candidates) {
        for (String c : candidates) {
            for (Map.Entry<String, Integer> e : headerIndex.entrySet()) {
                if (e.getKey().equalsIgnoreCase(c)) {
                    return e.getValue();
                }
            }
        }
        return null;
    }

    private Charset resolveCharset() {
        try {
            return Charset.forName(stockMasterProperties.csvCharset());
        } catch (Exception e) {
            log.warn("설정된 CSV charset({})을 사용할 수 없어 UTF-8로 대체합니다.", stockMasterProperties.csvCharset());
            return StandardCharsets.UTF_8;
        }
    }

    private boolean loadFromCacheFile() {
        try {
            Path path = Path.of(stockMasterProperties.cacheFilePath());
            if (!Files.isRegularFile(path)) {
                log.info("캐시 파일이 없습니다: {}", path.toAbsolutePath());
                return false;
            }
            List<StockInfo> list = objectMapper.readValue(path.toFile(), new TypeReference<>() {});
            cache.set(list);
            log.info("캐시 파일에서 종목 로드 완료: {}건", list.size());
            return true;
        } catch (Exception e) {
            log.warn("캐시 파일 로드 실패: {}", e.getMessage());
            return false;
        }
    }

    private void loadSeedFromClasspath() {
        try {
            ClassPathResource resource = new ClassPathResource("data/seed-stocks.json");
            if (!resource.exists()) {
                log.warn("클래스패스 시드(data/seed-stocks.json)가 없습니다.");
                return;
            }
            try (InputStream in = resource.getInputStream()) {
                List<StockInfo> list = objectMapper.readValue(in, new TypeReference<>() {});
                cache.set(list);
                log.info("시드 종목 로드 완료: {}건", list.size());
            }
        } catch (Exception e) {
            log.warn("시드 종목 로드 실패: {}", e.getMessage());
        }
    }

    private void writeCacheFile(List<StockInfo> stocks) {
        try {
            Path path = Path.of(stockMasterProperties.cacheFilePath());
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), stocks);
            log.info("종목 캐시 파일 저장: {}", path.toAbsolutePath());
        } catch (Exception e) {
            log.error("캐시 파일 저장 실패: {}", e.getMessage(), e);
        }
    }

    public static String normalizeCode6(String raw) {
        if (raw == null) {
            return "";
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.isEmpty()) {
            return "";
        }
        String padded = String.format("%6s", digits).replace(' ', '0');
        return padded.length() > 6 ? padded.substring(padded.length() - 6) : padded;
    }
}
