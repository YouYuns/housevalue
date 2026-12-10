package com.housevalue.controller;

import com.housevalue.service.KakaoAuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/bookmarks")
@RequiredArgsConstructor
public class BookmarkController {

    private final KakaoAuthService kakaoAuthService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    @GetMapping
    public ResponseEntity<?> list(
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        try {
            Long userId = kakaoAuthService.verifyBearerToken(authHeader);
            List<String> rows = jdbcTemplate.queryForList(
                    "SELECT snapshot_json FROM user_bookmark WHERE user_id = ? ORDER BY created_at DESC LIMIT 30",
                    String.class,
                    userId
            );
            List<Map<String, Object>> result = new ArrayList<>();
            for (String json : rows) {
                try {
                    result.add(objectMapper.readValue(json, new TypeReference<>() {}));
                } catch (Exception ignored) {
                }
            }
            return ResponseEntity.ok(Map.of("bookmarks", result));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "로그인이 필요합니다."));
        }
    }

    @PostMapping
    public ResponseEntity<?> save(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody Map<String, Object> complex
    ) {
        try {
            Long userId = kakaoAuthService.verifyBearerToken(authHeader);
            if (!(complex.get("complexId") instanceof Number cid) || !(complex.get("areaType") instanceof Number at)) {
                return ResponseEntity.badRequest().body(Map.of("error", "complexId와 areaType이 필요합니다."));
            }
            String snapshotJson = objectMapper.writeValueAsString(complex);
            jdbcTemplate.update("""
                    INSERT INTO user_bookmark (user_id, complex_id, area_type, snapshot_json, created_at)
                    VALUES (?, ?, ?, ?, NOW())
                    ON CONFLICT (user_id, complex_id, area_type)
                    DO UPDATE SET snapshot_json = EXCLUDED.snapshot_json, created_at = NOW()
                    """, userId, cid.longValue(), at.shortValue(), snapshotJson);
            return ResponseEntity.ok(Map.of("saved", true));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "로그인이 필요합니다."));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", "찜 저장 실패"));
        }
    }

    @DeleteMapping("/{complexId}/{areaType}")
    public ResponseEntity<?> remove(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long complexId,
            @PathVariable Short areaType
    ) {
        try {
            Long userId = kakaoAuthService.verifyBearerToken(authHeader);
            jdbcTemplate.update(
                    "DELETE FROM user_bookmark WHERE user_id = ? AND complex_id = ? AND area_type = ?",
                    userId, complexId, areaType
            );
            return ResponseEntity.ok(Map.of("deleted", true));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "로그인이 필요합니다."));
        }
    }
}
