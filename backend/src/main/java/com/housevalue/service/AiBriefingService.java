package com.housevalue.service;

import com.housevalue.config.HouseValueProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiBriefingService {

    private final RestClient restClient;
    private final HouseValueProperties props;

    @SuppressWarnings("unchecked")
    public String generateBriefing(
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
            Integer subwayDistM
    ) {
        String apiKey = props.getGemini().getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            return buildRuleBasedBriefing(aptName, areaType, recentAvgPrice, dropRate, jeonseRatio, households, buildYear, parkingPerHh, subwayName, subwayDistM);
        }

        try {
            String prompt = String.format(
                    "너는 한국 부동산 데이터 분석가다. 아래 아파트 단지 데이터를 보고 장점 2가지와 주의할 단점 1가지를 한국어 2문장(110자 이내)으로 핵심만 요약해라.\n" +
                    "단지: %s (%s, 전용 %d㎡), 최근 시세: %d만원, 전고점 대비 하락률: %.1f%%, 전세가율: %s, 세대수: %s, 준공: %s년, 주차: %s, 역: %s(%sm)",
                    aptName, umdNm, areaType, recentAvgPrice,
                    dropRate != null ? dropRate : 0.0,
                    jeonseRatio != null ? String.format("%.1f%%", jeonseRatio) : "정보없음",
                    households != null ? households + "세대" : "정보없음",
                    buildYear != null ? buildYear : "미상",
                    parkingPerHh != null ? parkingPerHh + "대" : "정보없음",
                    subwayName != null ? subwayName : "미상",
                    subwayDistM != null ? subwayDistM : "미상"
            );

            String url = String.format(
                    "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s",
                    props.getGemini().getModel(), apiKey
            );

            Map<String, Object> body = Map.of(
                    "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt))))
            );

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
                if (parts != null && !parts.isEmpty()) {
                    return String.valueOf(parts.get(0).get("text")).trim();
                }
            }
        } catch (Exception e) {
            log.warn("Gemini API briefing failed for {}: {}", aptName, e.getMessage());
        }

        return buildRuleBasedBriefing(aptName, areaType, recentAvgPrice, dropRate, jeonseRatio, households, buildYear, parkingPerHh, subwayName, subwayDistM);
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
