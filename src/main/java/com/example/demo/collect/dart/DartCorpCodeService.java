package com.example.demo.collect.dart;

import com.example.demo.config.DartProperties;
import com.example.demo.stock.search.StockMasterService;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.boot.context.event.ApplicationReadyEvent;

/**
 * DART 고유번호(corp_code 8자리)와 상장 종목코드(6자리) 매핑을 메모리에 보관합니다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DartCorpCodeService {

    private final RestTemplate restTemplate;
    private final DartProperties dartProperties;

    private final AtomicReference<Map<String, String>> stock6ToCorp8 =
            new AtomicReference<>(Map.of());

    public Optional<String> findCorpCode8(String stockCode6) {
        String normalized = StockMasterService.normalizeCode6(stockCode6);
        if (!StringUtils.hasText(normalized)) {
            return Optional.empty();
        }
        return Optional.ofNullable(stock6ToCorp8.get().get(normalized));
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        refreshBestEffort();
    }

    public void refreshBestEffort() {
        if (!dartProperties.enabled()) {
            log.info("DART 연동이 비활성화되어 있습니다.");
            return;
        }
        if (!StringUtils.hasText(dartProperties.apiKey()) || "YOUR_DART_API_KEY".equals(dartProperties.apiKey())) {
            log.warn("DART API 키가 설정되지 않았습니다. 환경변수 DART_API_KEY 를 확인하세요.");
            return;
        }
        try {
            String url = UriComponentsBuilder.fromUriString(trimSlash(dartProperties.baseUrl()) + "/corpCode.xml")
                    .queryParam("crtfc_key", dartProperties.apiKey())
                    .build(true)
                    .toUriString();
            log.info("DART corpCode.xml(ZIP) 다운로드를 시작합니다.");
            ResponseEntity<byte[]> response = restTemplate.getForEntity(url, byte[].class);
            byte[] body = response.getBody();
            if (body == null || body.length == 0) {
                throw new IllegalStateException("corpCode 응답이 비어 있습니다.");
            }
            Map<String, String> map = parseCorpCodeZip(body);
            stock6ToCorp8.set(Map.copyOf(map));
            log.info("DART corp_code 매핑 로드 완료: {}건", map.size());
        } catch (Exception e) {
            log.error("DART corp_code 매핑 로드 실패: {}", e.getMessage(), e);
        }
    }

    private Map<String, String> parseCorpCodeZip(byte[] zipBytes) throws Exception {
        Map<String, String> map = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName();
                if (!name.toLowerCase().endsWith(".xml")) {
                    continue;
                }
                byte[] xmlBytes = zis.readAllBytes();
                try (InputStream in = new ByteArrayInputStream(xmlBytes)) {
                    parseCorpXml(in, map);
                }
            }
        }
        return map;
    }

    private void parseCorpXml(InputStream in, Map<String, String> map) throws Exception {
        XMLInputFactory factory = XMLInputFactory.newInstance();
        factory.setProperty(XMLInputFactory.IS_COALESCING, Boolean.TRUE);
        XMLStreamReader reader = factory.createXMLStreamReader(in);
        String corpCode = null;
        String stockCode = null;
        boolean inCorp = false;
        StringBuilder textBuf = new StringBuilder();
        String activeField = null;
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                String local = reader.getLocalName();
                if ("corp".equals(local)) {
                    inCorp = true;
                    corpCode = null;
                    stockCode = null;
                } else if (inCorp && ("corp_code".equals(local) || "stock_code".equals(local))) {
                    activeField = local;
                    textBuf.setLength(0);
                }
            } else if (event == XMLStreamConstants.CHARACTERS && inCorp && activeField != null) {
                textBuf.append(reader.getText());
            } else if (event == XMLStreamConstants.END_ELEMENT) {
                String local = reader.getLocalName();
                if ("corp_code".equals(local) && inCorp) {
                    corpCode = textBuf.toString().trim();
                    activeField = null;
                } else if ("stock_code".equals(local) && inCorp) {
                    stockCode = textBuf.toString().trim();
                    activeField = null;
                } else if ("corp".equals(local)) {
                    if (StringUtils.hasText(stockCode) && StringUtils.hasText(corpCode)) {
                        String key = StockMasterService.normalizeCode6(stockCode);
                        if (StringUtils.hasText(key)) {
                            map.putIfAbsent(key, corpCode);
                        }
                    }
                    inCorp = false;
                    activeField = null;
                }
            }
        }
        reader.close();
    }

    private static String trimSlash(String base) {
        if (base == null) {
            return "";
        }
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }
}
