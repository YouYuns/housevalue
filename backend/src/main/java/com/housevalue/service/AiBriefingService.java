package com.housevalue.service;

import com.housevalue.config.HouseValueProperties;
import com.housevalue.repository.AptAreaScoreRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiBriefingService {

    private final RestClient restClient;
    private final HouseValueProperties props;
    private final AptAreaScoreRepository scoreRepository;

    @SuppressWarnings("unchecked")
    public String generateBriefing(
            Long scoreId,
            boolean allowLlmCall,
            String aptName,
            String umdNm,
            Short areaType,
            Long recentAvgPrice,
            Double dropRate,
            Double jeonseRatio,
            Integer households,
            Short buildYear,
            Double parkingPerHh,
            String subwayName,
            Integer subwayDistM,
            List<String> catalystTags
    ) {
        String apiKey = props.getGemini().getApiKey();
        if (!allowLlmCall || apiKey == null || apiKey.isBlank()) {
            return buildRuleBasedBriefing(aptName, areaType, recentAvgPrice, dropRate, jeonseRatio, households, buildYear, parkingPerHh, subwayName, subwayDistM);
        }

        try {
            String tagsStr = (catalystTags != null && !catalystTags.isEmpty())
                    ? String.join(", ", catalystTags)
                    : "특이 호재 없음";

            String prompt = String.format(
                    "너는 한국 아파트 전문 부동산 애널리스트다. 아래 실거래·입지·호재 데이터를 바탕으로 " +
                    "① 핵심 장점·호재 1문장, ② 매수 전 꼭 체크할 리스크 1문장 — 총 2문장(공백 포함 120자 이내, 자연스러운 해요체)으로 요약해라.\n" +
                    "단지: %s (%s, 전용 %d㎡), 최신 실거래가: %d만원, 전고점 대비 하락률: %.1f%%, 전세가율: %s, " +
                    "세대수: %s, 준공: %s년, 주차: %s, 최근접역: %s(%sm), 호재태그: %s",
                    aptName, umdNm, areaType, recentAvgPrice,
                    dropRate != null ? dropRate : 0.0,
                    jeonseRatio != null ? String.format("%.1f%%", jeonseRatio) : "정보없음",
                    households != null ? households + "세대" : "정보없음",
                    buildYear != null ? buildYear : "미상",
                    parkingPerHh != null ? parkingPerHh + "대" : "정보없음",
                    subwayName != null ? subwayName : "미상",
                    subwayDistM != null ? subwayDistM : "미상",
                    tagsStr
            );

            String text = callGeminiText(prompt, false);
            if (text != null && !text.isBlank()) {
                if (scoreId != null) {
                    saveSummaryQuietly(scoreId, text);
                }
                return text;
            }
        } catch (Exception e) {
            log.warn("Gemini API briefing failed for {}: {}", aptName, e.getMessage());
        }

        return buildRuleBasedBriefing(aptName, areaType, recentAvgPrice, dropRate, jeonseRatio, households, buildYear, parkingPerHh, subwayName, subwayDistM);
    }

    @SuppressWarnings("unchecked")
    public String callGeminiText(String prompt, boolean jsonMode) {
        return callGeminiText(prompt, jsonMode, false);
    }

    @SuppressWarnings("unchecked")
    public String callGeminiText(String prompt, boolean jsonMode, boolean useGoogleSearch) {
        String apiKey = props.getGemini().getApiKey();
        if (apiKey == null || apiKey.isBlank()) return null;

        String url = String.format(
                "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s",
                props.getGemini().getModel(), apiKey.trim()
        );

        java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))));
        if (useGoogleSearch) {
            body.put("tools", List.of(Map.of("google_search", Map.of())));
        }
        if (jsonMode && !useGoogleSearch) {
            body.put("generationConfig", Map.of("responseMimeType", "application/json", "temperature", 0.1));
        } else {
            body.put("generationConfig", Map.of("temperature", 0.2, "maxOutputTokens", 600));
        }

        Map<String, Object> res = restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);

        if (res != null && res.get("candidates") instanceof List<?> candidates && !candidates.isEmpty()) {
            Map<String, Object> c0 = (Map<String, Object>) candidates.get(0);
            Map<String, Object> content = (Map<String, Object>) c0.get("content");
            List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
            if (parts != null && !parts.isEmpty() && parts.get(0).get("text") != null) {
                return String.valueOf(parts.get(0).get("text")).trim();
            }
        }
        return null;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveSummaryQuietly(Long scoreId, String summary) {
        try {
            scoreRepository.updateAiSummary(scoreId, summary);
        } catch (Exception e) {
            log.warn("Failed to cache ai_summary for scoreId={}: {}", scoreId, e.getMessage());
        }
    }

    private String buildRuleBasedBriefing(
            String aptName,
            Short areaType,
            Long recentAvgPrice,
            Double dropRate,
            Double jeonseRatio,
            Integer households,
            Short buildYear,
            Double parkingPerHh,
            String subwayName,
            Integer subwayDistM
    ) {
        StringBuilder sb = new StringBuilder();
        if (dropRate != null && dropRate >= 10.0) {
            sb.append(String.format("전고점 대비 %.1f%% 저평가 구간이며, ", dropRate));
        } else if (jeonseRatio != null && jeonseRatio >= 60.0) {
            sb.append(String.format("전세가율 %.1f%%로 하락 방어력이 탄탄하며, ", jeonseRatio));
        } else {
            sb.append(String.format("전용 %d㎡ 기준 실거래 흐름이 안정적이며, ", areaType != null ? areaType : 84));
        }

        if (households != null && households >= 800) {
            sb.append(String.format("%,d세대 대단지 프리미엄을 갖췄습니다. ", households));
        } else if (subwayName != null && subwayDistM != null && subwayDistM <= 600) {
            sb.append(String.format("%s 도보권(%dm) 입지가 강점입니다. ", subwayName, subwayDistM));
        } else {
            sb.append("예산 대비 입지 가성비가 우수합니다. ");
        }

        if (parkingPerHh != null && parkingPerHh < 1.0) {
            sb.append(String.format("단, 세대당 주차 %.2f대로 주차 환경은 현장 확인이 필요합니다.", parkingPerHh));
        } else if (buildYear != null && buildYear <= 1998) {
            sb.append(String.format("단, %d년 준공 구축이므로 내부 수리비와 재건축 진행 여부를 체크하세요.", buildYear));
        } else {
            sb.append("임장 시 동별 채광과 실제 호가 격차를 함께 확인해 보세요.");
        }
        return sb.toString();
    }
}
