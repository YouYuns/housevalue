package com.housevalue.service;

import com.housevalue.config.HouseValueProperties;
import com.housevalue.repository.AptComplexRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class KakaoInfraService {

    private final RestClient restClient;
    private final HouseValueProperties props;
    private final AptComplexRepository complexRepository;

    private final Map<Long, Map<String, Object>> cache = new ConcurrentHashMap<>();

    public Map<String, Object> getNearbyInfra(Long complexId, Double lat, Double lng) {
        String kakaoKey = props.getKakao().getRestApiKey();
        if (kakaoKey == null || kakaoKey.isBlank()) {
            return Map.of("available", false, "reason", "KAKAO_REST_API_KEY 미설정");
        }
        if (lat == null || lng == null) {
            return Map.of("available", false, "reason", "좌표 정보 없음");
        }
        if (cache.containsKey(complexId)) {
            return cache.get(complexId);
        }

        try {
            int martCount = countCategory(kakaoKey.trim(), "MT1", lng, lat, 1500);
            int hospitalCount = countCategory(kakaoKey.trim(), "HP8", lng, lat, 1000);
            int academyCount = countCategory(kakaoKey.trim(), "AC5", lng, lat, 1000);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("available", true);
            result.put("martCount", martCount);
            result.put("hospitalCount", hospitalCount);
            result.put("academyCount", academyCount);
            cache.put(complexId, result);
            return result;
        } catch (Exception e) {
            log.warn("Kakao infra lookup failed for complexId={}: {}", complexId, e.getMessage());
            return Map.of("available", false, "reason", "주변 인프라 조회 실패");
        }
    }

    @SuppressWarnings("unchecked")
    private int countCategory(String kakaoKey, String categoryCode, double lng, double lat, int radiusM) {
        URI uri = UriComponentsBuilder.fromUriString("https://dapi.kakao.com/v2/local/search/category.json")
                .queryParam("category_group_code", categoryCode)
                .queryParam("x", lng)
                .queryParam("y", lat)
                .queryParam("radius", radiusM)
                .queryParam("size", 1)
                .build()
                .toUri();

        Map<String, Object> res = restClient.get()
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, "KakaoAK " + kakaoKey)
                .retrieve()
                .body(Map.class);

        if (res != null && res.get("meta") instanceof Map<?, ?> meta && meta.get("total_count") instanceof Number n) {
            return n.intValue();
        }
        return 0;
    }
}
