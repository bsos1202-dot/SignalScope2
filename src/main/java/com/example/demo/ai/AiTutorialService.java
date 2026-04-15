package com.example.demo.ai;

import com.example.demo.collect.dart.DartApiClient;
import com.example.demo.collect.dart.DartCorpCodeService;
import com.example.demo.collect.dart.dto.DartListItem;
import com.example.demo.collect.kis.KisApiClient;
import com.example.demo.collect.kis.dto.KisPriceOutput;
import com.example.demo.collect.news.NewsCollector;
import com.example.demo.stock.search.StockInfo;
import com.example.demo.stock.search.StockMasterService;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiTutorialService {

    private final StockMasterService stockMasterService;
    private final KisApiClient kisApiClient;
    private final DartCorpCodeService dartCorpCodeService;
    private final DartApiClient dartApiClient;
    private final NewsCollector newsCollector;
    private final OpenAiClient openAiClient;

    public String generateWhyTutorial(String code6) {
        String normalized = StockMasterService.normalizeCode6(code6);
        if (!StringUtils.hasText(normalized)) {
            return "종목코드가 비어 있거나 형식이 올바르지 않습니다. 6자리 숫자로 입력해 주세요.";
        }

        Optional<StockInfo> stockOpt = stockMasterService.findByCode6(normalized);
        if (stockOpt.isEmpty()) {
            return "해당 종목코드를 종목 마스터에서 찾을 수 없습니다. 마스터 갱신 설정(APP_STOCK_MASTER_* )을 확인해 주세요.";
        }
        StockInfo stock = stockOpt.get();

        Optional<KisPriceOutput> priceOpt = kisApiClient.fetchDomesticPrice(stock.code6Digits());
        Optional<String> corp8 = dartCorpCodeService.findCorpCode8(stock.code6Digits());
        List<DartListItem> disclosures =
                corp8.map(c -> dartApiClient.fetchRecentDisclosures(c, 90, 10)).orElseGet(List::of);
        List<String> headlines = newsCollector.collectHeadlines(stock.name());
        for(String el : headlines) {
            log.info("[뉴스] {}", el);
        }
        if(headlines.isEmpty()) {
            log.info("[뉴스] 뉴스 수집 실패");
        }

        String facts = buildFactsBlock(stock, priceOpt, corp8, disclosures, headlines);

        String system = """
                당신은 주식 투자를 처음 시작하는 사람들에게 단기간 종목이 왜 움직였는지를 알려주는 가이드입니다.
                많은 사람들이 주식 가격이 왜 움직였는지 이해를 돕는 것이 우리의 가장 큰 목표입니다.
                사용자들은 지식의 편차가 심하므로, 전문 용어를 최대한 배제하고 쉽게 비유해서 설명해야 합니다.
                제공된 '현재 주가 상황'을 먼저 짚어주고, 공시와 뉴스를 바탕으로 그 주가가 왜 그렇게 움직이고 있는지 인과관계를 설명하세요.
                현재가는 민감한 정보이니 명시하지 않고 변동율만 노출해줘(인과관계 상 필요없다면 노출 안해도 되).
                사용자가 스스로 시장을 이해하고 당사 MTS에 계속 머물며 학습하고 싶도록 작성해 주세요.""";

        Optional<String> llm = openAiClient.chatCompletion(system, facts);
        return llm.orElseGet(() -> fallbackWithoutLlm(facts));
    }

    private String buildFactsBlock(
            StockInfo stock,
            Optional<KisPriceOutput> priceOpt,
            Optional<String> corp8,
            List<DartListItem> disclosures,
            List<String> headlines) {
        StringBuilder sb = new StringBuilder();
        sb.append("[종목 정보]\n");
        sb.append("- 종목명: ").append(stock.name()).append("\n");
        sb.append("- 시장: ").append(stock.market()).append("\n");
        sb.append("- 종목코드(6자리): ").append(stock.code6Digits()).append("\n");
        sb.append("- DART corp_code(8자리): ")
                .append(corp8.orElse("(매핑 없음 — DART API 키/매핑 로드 상태를 확인)"))
                .append("\n\n");

        sb.append("[실시간 시세(KIS)]\n");
        if (priceOpt.isEmpty()) {
            sb.append("- 조회 실패 또는 미설정(환경변수 KIS_* 확인)\n\n");
        } else {
            KisPriceOutput p = priceOpt.get();
            sb.append("- 현재가: ").append(nullToDash(p.stckPrpr())).append("\n");
            sb.append("- 전일대비: ").append(nullToDash(p.prdyVrss())).append("\n");
            sb.append("- 등락률(%): ").append(nullToDash(p.prdyCtrt())).append("\n");
            sb.append("- 누적거래량: ").append(nullToDash(p.acmlVol())).append("\n\n");
        }

        sb.append("[최근 공시 요약(DART list)]\n");
        if (disclosures.isEmpty()) {
            sb.append("- 조회 결과 없음(공시가 없거나 corp_code 매핑/API 문제일 수 있음)\n\n");
        } else {
            for (DartListItem d : disclosures) {
                sb.append("- ")
                        .append(nullToDash(d.rceptDt()))
                        .append(" | ")
                        .append(nullToDash(d.reportNm()))
                        .append("\n");
            }
            sb.append("\n");
        }

        sb.append("[뉴스 헤드라인(구글/네이버)]\n");
        if (headlines.isEmpty()) {
            sb.append("- 수집 실패 또는 결과 없음\n");
        } else {
            for (String h : headlines) {
                sb.append("- ").append(h).append("\n");
            }
        }
        sb.append("\n[요청]\n");
        sb.append("위 사실을 바탕으로 공시나 뉴스가 이 가격 움직임에 '왜' 영향을 주고 있는지? 를 3줄로 쉽게 설명해 줘.\n");
        return sb.toString();
    }

    private String fallbackWithoutLlm(String facts) {
        return facts
                + "\n\n[안내]\n"
                + "OpenAI 응답을 생성하지 못했습니다. OPENAI_API_KEY 및 네트워크 상태를 확인한 뒤 다시 시도해 주세요.\n"
                + "위 사실 블록만으로도 참고용으로 활용할 수 있습니다.\n";
    }

    private static String nullToDash(String v) {
        return StringUtils.hasText(v) ? v : "-";
    }
}
