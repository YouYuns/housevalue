package com.housevalue.service;

import com.housevalue.config.HouseValueProperties;
import com.housevalue.domain.AppUser;
import com.housevalue.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class KakaoAuthService {

    private static final String KAKAO_TOKEN_URL = "https://kauth.kakao.com/oauth/token";
    private static final String KAKAO_USER_URL = "https://kapi.kakao.com/v2/user/me";

    private final RestClient restClient;
    private final HouseValueProperties props;
    private final AppUserRepository userRepository;
    private final ObjectMapper objectMapper;

    public Map<String, Object> getConfig() {
        String key = props.getKakao().getRestApiKey();
        boolean configured = key != null && !key.isBlank();
        return Map.of(
                "clientId", configured ? key.trim() : "",
                "configured", configured
        );
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> loginWithCode(String code, String redirectUri) {
        String clientId = props.getKakao().getRestApiKey();
        if (clientId == null || clientId.isBlank()) {
            throw new IllegalStateException("서버에 KAKAO_REST_API_KEY가 설정되지 않았습니다.");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", clientId.trim());
        form.add("redirect_uri", redirectUri);
        form.add("code", code);
        String clientSecret = props.getKakao().getClientSecret();
        if (clientSecret != null && !clientSecret.isBlank()) {
            form.add("client_secret", clientSecret.trim());
        }

        Map<String, Object> tokenRes = restClient.post()
                .uri(KAKAO_TOKEN_URL)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);

        if (tokenRes == null || tokenRes.get("access_token") == null) {
            throw new IllegalStateException("카카오 액세스 토큰 발급에 실패했습니다.");
        }

        String accessToken = String.valueOf(tokenRes.get("access_token"));

        Map<String, Object> kakaoUser = restClient.get()
                .uri(KAKAO_USER_URL)
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(Map.class);

        if (kakaoUser == null || kakaoUser.get("id") == null) {
            throw new IllegalStateException("카카오 사용자 정보를 불러오지 못했습니다.");
        }

        Long kakaoId = ((Number) kakaoUser.get("id")).longValue();
        String nickname = "집핀회원";
        String profileImage = null;
        String email = null;

        Object accountObj = kakaoUser.get("kakao_account");
        if (accountObj instanceof Map<?, ?> account) {
            if (account.get("email") != null) {
                email = String.valueOf(account.get("email"));
            }
            Object profileObj = account.get("profile");
            if (profileObj instanceof Map<?, ?> profile) {
                if (profile.get("nickname") != null && !String.valueOf(profile.get("nickname")).isBlank()) {
                    nickname = String.valueOf(profile.get("nickname"));
                }
                if (profile.get("thumbnail_image_url") != null) {
                    profileImage = String.valueOf(profile.get("thumbnail_image_url"));
                } else if (profile.get("profile_image_url") != null) {
                    profileImage = String.valueOf(profile.get("profile_image_url"));
                }
            }
        }

        AppUser user = userRepository.findByKakaoId(kakaoId)
                .orElseGet(() -> AppUser.builder().kakaoId(kakaoId).build());
        user.setNickname(nickname);
        if (profileImage != null) user.setProfileImageUrl(profileImage);
        if (email != null) user.setEmail(email);
        user = userRepository.save(user);

        String jwt = issueToken(user.getId(), kakaoId);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", jwt);
        out.put("user", toUserDto(user));
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMe(Long userId) {
        AppUser user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));
        return Map.of("user", toUserDto(user));
    }

    @Transactional
    public Map<String, Object> saveProfile(Long userId, Map<String, Object> profile, String lastChatSummary) {
        AppUser user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));
        try {
            if (profile != null) {
                user.setProfileJson(objectMapper.writeValueAsString(profile));
            }
            if (lastChatSummary != null) {
                user.setLastChatSummary(lastChatSummary);
            }
            user = userRepository.save(user);
            return Map.of(
                    "ok", true,
                    "updatedAt", user.getUpdatedAt() != null ? user.getUpdatedAt().toString() : Instant.now().toString()
            );
        } catch (Exception e) {
            throw new IllegalStateException("프로필 저장 중 오류가 발생했습니다.", e);
        }
    }

    public Long verifyBearerToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new IllegalArgumentException("로그인이 필요합니다.");
        }
        String token = authorizationHeader.substring(7).trim();
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("유효하지 않은 토큰입니다.");
        }

        String signingInput = parts[0] + "." + parts[1];
        String expectedSig = hmacSha256Url(signingInput, props.getAuth().getJwtSecret());
        if (!MessageDigest.isEqual(
                expectedSig.getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalArgumentException("토큰 서명이 올바르지 않습니다.");
        }

        try {
            byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[1]);
            Map<String, Object> payload = objectMapper.readValue(payloadBytes, new TypeReference<>() {});
            long exp = ((Number) payload.get("exp")).longValue();
            if (Instant.now().getEpochSecond() > exp) {
                throw new IllegalArgumentException("로그인 세션이 만료되었습니다. 다시 로그인해 주세요.");
            }
            return ((Number) payload.get("sub")).longValue();
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("토큰 파싱에 실패했습니다.");
        }
    }

    private String issueToken(Long userId, Long kakaoId) {
        try {
            String headerJson = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
            long now = Instant.now().getEpochSecond();
            long exp = Instant.now().plus(30, ChronoUnit.DAYS).getEpochSecond();
            Map<String, Object> payload = Map.of(
                    "sub", userId,
                    "kid", kakaoId,
                    "iat", now,
                    "exp", exp
            );
            String h = base64Url(headerJson.getBytes(StandardCharsets.UTF_8));
            String p = base64Url(objectMapper.writeValueAsBytes(payload));
            String sig = hmacSha256Url(h + "." + p, props.getAuth().getJwtSecret());
            return h + "." + p + "." + sig;
        } catch (Exception e) {
            throw new IllegalStateException("JWT 발급 실패", e);
        }
    }

    private String hmacSha256Url(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return base64Url(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC 서명 실패", e);
        }
    }

    private String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private Map<String, Object> toUserDto(AppUser user) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", user.getId());
        dto.put("kakaoId", user.getKakaoId());
        dto.put("nickname", user.getNickname());
        dto.put("profileImageUrl", user.getProfileImageUrl());
        dto.put("email", user.getEmail());
        dto.put("lastChatSummary", user.getLastChatSummary());
        if (user.getProfileJson() != null && !user.getProfileJson().isBlank()) {
            try {
                Map<String, Object> parsed = objectMapper.readValue(user.getProfileJson(), new TypeReference<>() {});
                dto.put("profile", parsed);
            } catch (Exception e) {
                log.warn("Failed to parse saved profile_json for user {}: {}", user.getId(), e.getMessage());
                dto.put("profile", null);
            }
        } else {
            dto.put("profile", null);
        }
        return dto;
    }
}
