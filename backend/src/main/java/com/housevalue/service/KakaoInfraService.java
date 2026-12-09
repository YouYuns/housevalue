package com.housevalue.service;

import com.housevalue.config.HouseValueProperties;
import com.housevalue.repository.AptComplexRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

    @Transactional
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

            if (complexId != null) {
                complexRepository.updateInfraCounts(complexId, martCount, hospitalCount, academyCount);
            }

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

    /**
     * 좌표는 있지만 카카오 상권·학원가(마트·병원·학원) DB 캐시가 비어 있는 단지 일괄 적재
     */
    @Transactional
    public Map<String, Object> syncMissingInfraCounts(int limit) {
        String kakaoKey = props.getKakao().getRestApiKey();
        if (kakaoKey == null || kakaoKey.isBlank()) {
            return Map.of("updated", 0, "skipped", 0, "message", "KAKAO_REST_API_KEY 미설정");
        }
        var targets = complexRepository.findCoordsMissingInfra(Math.max(1, Math.min(limit, 300)));
        int updated = 0;
        int skipped = 0;
        for (var row : targets) {
            try {
                int mart = countCategory(kakaoKey.trim(), "MT1", row.getLng(), row.getLat(), 1500);
                int hosp = countCategory(kakaoKey.trim(), "HP8", row.getLng(), row.getLat(), 1000);
                int acad = countCategory(kakaoKey.trim(), "AC5", row.getLng(), row.getLat(), 1000);
                complexRepository.updateInfraCounts(row.getId(), mart, hosp, acad);
                updated++;
            } catch (Exception e) {
                skipped++;
            }
        }
        return Map.of("updated", updated, "skipped", skipped, "message", "카카오 상권·학원가 인프라 DB 동기화 완료");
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
