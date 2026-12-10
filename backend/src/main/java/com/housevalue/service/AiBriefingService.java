package com.housevalue.service;

import com.housevalue.config.HouseValueProperties;
import com.housevalue.repository.AptAreaScoreRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiBriefingService {

    private final RestClient restClient;
    private final HouseValueProperties props;
    private final AptAreaScoreRepository scoreRepository;
    private final ObjectMapper objectMapper;
    private final java.util.Map<Long, Map<String, Object>> newsCache = new java.util.concurrent.ConcurrentHashMap<>();

    public Map<String, Object> getLiveNewsCatalyst(Long complexId, String umdNm, String aptName) {
        if (newsCache.containsKey(complexId)) {
            return newsCache.get(complexId);
        }

        String baseQ = ((umdNm != null ? umdNm : "") + " " + (aptName != null ? aptName : "")).trim();
        List<Map<String, String>> newsArticles = fetchNaverApiHubSearch("news", baseQ + " 개발", 4);
        if (newsArticles.isEmpty() && umdNm != null && !umdNm.isBlank()) {
            newsArticles = fetchNaverApiHubSearch("news", umdNm + " 개발", 4);
        }
        List<Map<String, String>> blogArticles = fetchNaverApiHubSearch("blog", baseQ + " 임장 실거주", 3);
        List<Map<String, String>> cafeArticles = fetchNaverApiHubSearch("cafearticle", baseQ + " 실거주", 3);

        List<Map<String, String>> articles = new java.util.ArrayList<>();
        articles.addAll(newsArticles);
        articles.addAll(blogArticles);
        articles.addAll(cafeArticles);

        String apiKey = props.getGemini().getApiKey();
        String summary = null;

        try {
            if (!articles.isEmpty() && apiKey != null && !apiKey.isBlank()) {
                StringBuilder newsContext = new StringBuilder();
                for (var a : newsArticles) {
                    newsContext.append("[뉴스] ").append(a.get("title")).append(" - ").append(a.get("description")).append("\n");
                }
                for (var a : blogArticles) {
                    newsContext.append("[블로그·임장] ").append(a.get("title")).append(" - ").append(a.get("description")).append("\n");
                }
                for (var a : cafeArticles) {
                    newsContext.append("[카페·실거주] ").append(a.get("title")).append(" - ").append(a.get("description")).append("\n");
                }
                String prompt = String.format(
                        "아래는 '%s %s' 관련 최신 네이버 뉴스·블로그 임장기·카페 실거주 글이다. 근거 기반으로 ① 핵심 호재·실거주 장점 ② 유의할 리스크를 한국어 2문장(130자 이내, 해요체)으로 요약해라.\n%s",
                        umdNm != null ? umdNm : "", aptName != null ? aptName : "", newsContext
                );
                summary = callGeminiText(prompt, false, false);
            } else if (apiKey != null && !apiKey.isBlank()) {
                String prompt = String.format(
                        "대한민국 '%s %s' 아파트 및 인근 지역의 최근 1년 이내 최신 부동산 뉴스·호재(재건축/리모델링, GTX·지하철 신설, 대규모 개발, 학군)와 유의할 리스크를 웹 검색해서 " +
                        "핵심만 깔끔한 한국어 2문장(130자 이내, 해요체)으로 요약해라. 확인된 최신 이슈가 없으면 해당 동네의 대표적인 입지·교통 특징을 2문장으로 간결히 설명해라.",
                        umdNm != null ? umdNm : "", aptName != null ? aptName : ""
                );
                summary = callGeminiText(prompt, false, true);
            }
        } catch (Exception e) {
            log.warn("Live news/blog/cafe catalyst lookup failed for {} {}: {}", umdNm, aptName, e.getMessage());
        }

        if ((summary != null && !summary.isBlank()) || !articles.isEmpty()) {
            Map<String, Object> out = new java.util.LinkedHashMap<>();
            out.put("available", true);
            out.put("source", !articles.isEmpty() ? "NAVER_NEWS_BLOG_CAFE" : "GEMINI_SEARCH");
            out.put("summary", summary != null && !summary.isBlank()
                    ? summary.trim()
                    : String.format("관련 뉴스 %d건 · 블로그 %d건 · 카페 글 %d건을 확인해 보세요.",
                        newsArticles.size(), blogArticles.size(), cafeArticles.size()));
            out.put("articles", articles.stream().limit(4).toList());
            newsCache.put(complexId, out);
            return out;
        }
        return Map.of("available", false, "reason", "최신 뉴스·블로그·카페 조회 실패");
    }

    public List<Map<String, String>> fetchNaverApiHubNews(String query) {
        return fetchNaverApiHubSearch("news", query, 5);
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, String>> fetchNaverApiHubSearch(String channel, String query, int display) {
        String keyId = props.getNaver().getApiKeyId();
        String key = props.getNaver().getApiKey();
        if (keyId == null || keyId.isBlank() || key == null || key.isBlank()) {
            return List.of();
        }
        try {
            java.net.URI uri = org.springframework.web.util.UriComponentsBuilder
                    .fromUriString("https://naverapihub.apigw.ntruss.com/search/v1/" + channel)
                    .queryParam("query", query)
                    .queryParam("display", display)
                    .queryParam("start", 1)
                    .queryParam("sort", "sim")
                    .queryParam("format", "json")
                    .build()
                    .encode()
                    .toUri();

            String raw = restClient.get()
                    .uri(uri)
                    .header("X-NCP-APIGW-API-KEY-ID", keyId.trim())
                    .header("X-NCP-APIGW-API-KEY", key.trim())
                    .retrieve()
                    .body(String.class);

            if (raw == null || raw.isBlank()) {
                return List.of();
            }
            Map<String, Object> res = objectMapper.readValue(raw, new TypeReference<>() {});
            if (res == null || !(res.get("items") instanceof List<?> items)) {
                return List.of();
            }
            List<Map<String, String>> out = new java.util.ArrayList<>();
            for (Object obj : items) {
                if (!(obj instanceof Map<?, ?> it)) continue;
                String title = stripHtml(it.get("title"));
                String desc = stripHtml(it.get("description"));
                String link = it.get("originallink") != null && !String.valueOf(it.get("originallink")).isBlank()
                        ? String.valueOf(it.get("originallink"))
                        : String.valueOf(it.get("link"));
                if (!title.isBlank()) {
                    out.add(Map.of("title", title, "description", desc, "link", link));
                }
            }
            return out;
        } catch (Exception e) {
            log.warn("NAVER API HUB news search failed for '{}': {}", query, e.getMessage());
            return List.of();
        }
    }

    private String stripHtml(Object val) {
        if (val == null) return "";
        return String.valueOf(val)
                .replaceAll("<[^>]*>", "")
                .replace("&quot;", "\"")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .trim();
    }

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

    /**
     * 응답 속도를 0.3초대로 유지하기 위해 미캐싱 단지의 Gemini 브리핑은 백그라운드 비동기로 생성·DB 캐싱
     */
    @Async
    public void generateAndCacheBriefingAsync(
            Long scoreId,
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
        generateBriefing(
                scoreId, true, aptName, umdNm, areaType, recentAvgPrice,
                dropRate, jeonseRatio, households, buildYear, parkingPerHh,
                subwayName, subwayDistM, catalystTags
        );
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
