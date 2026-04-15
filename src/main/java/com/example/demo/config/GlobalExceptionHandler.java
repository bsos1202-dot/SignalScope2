package com.example.demo.config;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    private static final MediaType TEXT_PLAIN_UTF8 =
            new MediaType("text", "plain", StandardCharsets.UTF_8);

    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleAny(Exception ex, WebRequest request) {
        log.error("요청 처리 중 오류가 발생했습니다: {}", ex.getMessage(), ex);
        String uri = "";
        if (request instanceof ServletWebRequest swr) {
            uri = swr.getRequest().getRequestURI();
        }
        String msg = "요청 처리 중 오류가 발생했습니다. 잠시 후 다시 시도해 주세요. (" + ex.getMessage() + ")";
        if (uri != null && uri.contains("/ai/")) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .contentType(TEXT_PLAIN_UTF8)
                    .body(msg);
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("message", msg));
    }
}
