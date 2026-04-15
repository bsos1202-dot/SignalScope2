package com.example.demo.ai;

import com.example.demo.ai.dto.OpenAiChatMessage;
import com.example.demo.ai.dto.OpenAiChatRequest;
import com.example.demo.ai.dto.OpenAiChatResponse;
import com.example.demo.config.OpenAiProperties;
import java.util.List;
import java.util.Optional;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class OpenAiClient {

    private final RestTemplate restTemplate;
    private final OpenAiProperties openAiProperties;

    public Optional<String> chatCompletion(String systemPrompt, String userPrompt) {
        if (!openAiProperties.enabled()) {
            log.info("OpenAI 연동이 비활성화되어 있습니다.");
            return Optional.empty();
        }
        if (!StringUtils.hasText(openAiProperties.apiKey()) || "YOUR_OPENAI_API_KEY".equals(openAiProperties.apiKey())) {
            log.warn("OpenAI API 키가 설정되지 않았습니다. 환경변수 OPENAI_API_KEY 를 확인하세요.");
            return Optional.empty();
        }
        String base = trimSlash(openAiProperties.baseUrl());
        String url = base + "/chat/completions";

        OpenAiChatRequest body = new OpenAiChatRequest(
                openAiProperties.model(),
                List.of(
                        new OpenAiChatMessage("system", systemPrompt),
                        new OpenAiChatMessage("user", userPrompt)),
                0.2);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(openAiProperties.apiKey());

        HttpEntity<OpenAiChatRequest> entity = new HttpEntity<>(body, headers);
        try {
            ResponseEntity<OpenAiChatResponse> response =
                    restTemplate.exchange(url, HttpMethod.POST, entity, OpenAiChatResponse.class);
            OpenAiChatResponse respBody = response.getBody();
            if (respBody == null
                    || respBody.choices() == null
                    || respBody.choices().isEmpty()
                    || respBody.choices().get(0).message() == null) {
                log.warn("OpenAI 응답 형식이 예상과 다릅니다.");
                return Optional.empty();
            }
            String text = respBody.choices().get(0).message().content();
            return Optional.ofNullable(text).map(String::strip).filter(StringUtils::hasText);
        } catch (Exception e) {
            log.error("OpenAI 호출 실패: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private static String trimSlash(String base) {
        if (base == null) {
            return "";
        }
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }
}
