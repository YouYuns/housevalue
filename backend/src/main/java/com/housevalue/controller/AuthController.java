package com.housevalue.controller;

import com.housevalue.service.KakaoAuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final KakaoAuthService kakaoAuthService;

    @GetMapping("/kakao/config")
    public Map<String, Object> kakaoConfig() {
        return kakaoAuthService.getConfig();
    }

    @PostMapping("/kakao/callback")
    public ResponseEntity<?> kakaoCallback(@RequestBody Map<String, String> body) {
        String code = body.get("code");
        String redirectUri = body.get("redirectUri");
        if (code == null || code.isBlank() || redirectUri == null || redirectUri.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "code와 redirectUri가 필요합니다."));
        }
        try {
            return ResponseEntity.ok(kakaoAuthService.loginWithCode(code, redirectUri));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", e.getMessage() != null ? e.getMessage() : "카카오 로그인에 실패했습니다."));
        }
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            Long userId = kakaoAuthService.verifyBearerToken(authHeader);
            return ResponseEntity.ok(kakaoAuthService.getMe(userId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", e.getMessage()));
        }
    }

    @PutMapping("/profile")
    @SuppressWarnings("unchecked")
    public ResponseEntity<?> saveProfile(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody Map<String, Object> body
    ) {
        try {
            Long userId = kakaoAuthService.verifyBearerToken(authHeader);
            Map<String, Object> profile = body.get("profile") instanceof Map<?, ?> m
                    ? (Map<String, Object>) m
                    : null;
            String lastChatSummary = body.get("lastChatSummary") != null
                    ? String.valueOf(body.get("lastChatSummary"))
                    : null;
            return ResponseEntity.ok(kakaoAuthService.saveProfile(userId, profile, lastChatSummary));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", e.getMessage()));
        }
    }
}
