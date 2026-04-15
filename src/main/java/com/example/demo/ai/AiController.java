package com.example.demo.ai;

import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AiController {

    private static final MediaType TEXT_PLAIN_UTF8 =
            new MediaType("text", "plain", StandardCharsets.UTF_8);

    private final AiTutorialService aiTutorialService;

    /** 시세·공시·뉴스를 종합해 ‘WHY’ 설명(plain text, UTF-8)을 반환합니다. */
    @GetMapping(value = "/ai/tutorial", produces = "text/plain;charset=UTF-8")
    public ResponseEntity<String> tutorial(@RequestParam("code") String code) {
        String body = aiTutorialService.generateWhyTutorial(code);
        return ResponseEntity.ok().contentType(TEXT_PLAIN_UTF8).body(body);
    }
}
