package com.housevalue.service;

import com.housevalue.config.HouseValueProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 하드코딩 없이 NAVER API HUB 실시간 뉴스 + Gemini 2.5 Flash 분석으로
 * 법정동별 대형 개발 호재(바이오시티·복합개발·GTX·재건축·업무지구 등)를 자동 점수화(0~20점)하여
 * apt_complex.ai_catalyst_score / ai_catalyst_tags에 DB 캐싱하는 서비스.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NewsCatalystScoringService {

    private final RestClient restClient;
    private final HouseValueProperties props;
    private final AiBriefingService aiBriefingService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /**
     * AI 뉴스 호재 점수가 없거나 7일 이상 지난 법정동(최대 limit개)을 대상으로
     * 네이버 실시간 뉴스를 수집하고 Gemini로 호재 점수(0~20점)와 핵심 태그를 산출해 DB에 반영합니다.
     */
    public Map<String, Object> syncDongNewsCatalysts(int limit) {
        String naverId = props.getNaver().getApiKeyId();
        String naverKey = props.getNaver().getApiKey();
        if (naverId == null || naverId.isBlank() || naverKey == null || naverKey.isBlank()) {
            return Map.of("updatedDongs", 0, "updatedComplexes", 0, "message", "NAVER API HUB 키 미설정");
        }

        List<Map<String, Object>> dongs = jdbcTemplate.queryForList("""
                SELECT c.sgg_cd, c.umd_nm, COUNT(*) AS cnt
                FROM apt_complex c
                WHERE c.ai_catalyst_updated_at IS NULL
                   OR c.ai_catalyst_updated_at < NOW() - INTERVAL '7 days'
                GROUP BY c.sgg_cd, c.umd_nm
                ORDER BY COUNT(*) DESC
                LIMIT ?
                """, Math.max(1, Math.min(limit, 80)));

        int updatedDongs = 0;
        int updatedComplexes = 0;
        int skipped = 0;

        for (Map<String, Object> row : dongs) {
            String sggCd = String.valueOf(row.get("sgg_cd"));
            String umdNm = String.valueOf(row.get("umd_nm"));
            try {
                List<String> headlines = fetchNewsHeadlines(naverId.trim(), naverKey.trim(), umdNm);
                if (headlines.isEmpty()) {
                    skipped++;
                    continue;
                }

                CatalystEval eval = evaluateWithGemini(umdNm, headlines);
                if (eval == null) {
                    skipped++;
                    continue;
                }

                String joinedTags = String.join(",", eval.tags());
                int affected = jdbcTemplate.update("""
                        UPDATE apt_complex
                        SET ai_catalyst_score = ?,
                            ai_catalyst_tags = ?,
                            ai_catalyst_summary = ?,
                            ai_catalyst_updated_at = NOW(),
                            updated_at = NOW()
                        WHERE sgg_cd = ? AND umd_nm = ?
                        """, eval.score(), joinedTags, eval.summary(), sggCd, umdNm);

                updatedDongs++;
                updatedComplexes += affected;
            } catch (Exception e) {
                log.warn("[NewsCatalyst] {}({}) 분석 실패: {}", umdNm, sggCd, e.getMessage());
                skipped++;
            }
        }

        return Map.of(
                "updatedDongs", updatedDongs,
                "updatedComplexes", updatedComplexes,
                "skipped", skipped,
                "message", String.format("AI 실시간 뉴스 호재 분석 완료 (%d개 동 · %d개 단지 반영)", updatedDongs, updatedComplexes)
        );
    }

    @SuppressWarnings("unchecked")
    private List<String> fetchNewsHeadlines(String keyId, String key, String umdNm) {
        List<String> all = new ArrayList<>();
        String[] queries = {
                umdNm + " 개발",
                umdNm + " 재건축",
                umdNm + " 호재"
        };
        for (String q : queries) {
            try {
                URI uri = UriComponentsBuilder
                        .fromUriString("https://naverapihub.apigw.ntruss.com/search/v1/news")
                        .queryParam("query", q)
                        .queryParam("display", 5)
                        .queryParam("start", 1)
                        .queryParam("sort", "sim")
                        .queryParam("format", "json")
                        .build()
                        .encode()
                        .toUri();

                String raw = restClient.get()
                        .uri(uri)
                        .header("X-NCP-APIGW-API-KEY-ID", keyId)
                        .header("X-NCP-APIGW-API-KEY", key)
                        .retrieve()
                        .body(String.class);

                if (raw == null || raw.isBlank()) continue;
                Map<String, Object> body = objectMapper.readValue(raw, new TypeReference<>() {});
                if (body.get("items") instanceof List<?> items) {
                    for (Object o : items) {
                        if (!(o instanceof Map<?, ?> m)) continue;
                        String title = cleanHtml(String.valueOf(m.get("title")));
                        String desc = cleanHtml(String.valueOf(m.get("description")));
                        if (!title.isBlank()) {
                            all.add(title + (desc.isBlank() ? "" : " - " + desc));
                        }
                    }
                }
            } catch (Exception e) {
                log.debug("[NewsCatalyst] 네이버 뉴스 조회 오류({}): {}", q, e.getMessage());
            }
        }
        return all;
    }

    private CatalystEval evaluateWithGemini(String umdNm, List<String> headlines) {
        String joined = String.join("\n", headlines.stream().limit(8).map(h -> "- " + h).toList());
        String prompt = """
                너는 대한민국 부동산 입지·개발호재 전문 애널리스트다.
                아래는 '%s' 일대의 최신 네이버 뉴스 헤드라인과 요약이다.
                실제 기사에 근거해 이 지역의 부동산 가치 상승에 기여하는 대형 개발 호재(예: 바이오시티/S-DBC, 서울아레나, GTX/신규철도, 복합환승센터, 국제업무지구/MICE, 대규모 재건축/신통기획/1기신도시 선도지구 등)를 평가해 순수 JSON으로만 응답하라.

                채점 기준 (score: 0~20 정수):
                - 17~20점: 초대형 국가·서울시 핵심 산업/업무/문화 복합개발 착공·확정 (예: 서울 디지털 바이오시티, 용산국제업무지구, 광운대역세권, 마곡 MICE, 잠실 MICE, GTX 환승센터 등)
                - 12~16점: 대규모 재건축·재개발 정비구역/안전진단 통과, 신규 철도 노선, 대형 상권·인프라 확정
                - 7~11점: 중규모 개발 계획, 생활 인프라 개선, 정비사업 초기 추진
                - 0~6점: 뚜렷한 대형 개발 호재 기사 없음 또는 단순 시황 기사

                규칙:
                - 기사에 실제로 언급된 호재만 tags에 최대 3개까지 12자 이내 명사로 추출 (없으면 빈 배열 []).
                - summary는 1문장 한국어 요약.
                - 반환 JSON 키: score(int, 0~20), tags(string array), summary(string)

                뉴스 목록:
                %s
                """.formatted(umdNm, joined);

        String raw = aiBriefingService.callGeminiText(prompt, true);
        if (raw == null || raw.isBlank()) {
            return fallbackKeywordEval(headlines);
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(raw, new TypeReference<>() {});
            int score = 6;
            if (parsed.get("score") instanceof Number n) {
                score = Math.max(0, Math.min(20, n.intValue()));
            }
            List<String> tags = new ArrayList<>();
            if (parsed.get("tags") instanceof List<?> list) {
                for (Object t : list) {
                    String s = String.valueOf(t).trim();
                    if (!s.isBlank() && tags.size() < 3) tags.add(s);
                }
            }
            String summary = parsed.get("summary") != null ? String.valueOf(parsed.get("summary")).trim() : "";
            return new CatalystEval(score, tags, summary);
        } catch (Exception e) {
            log.warn("[NewsCatalyst] Gemini JSON 파싱 실패({}): {}", umdNm, e.getMessage());
            return fallbackKeywordEval(headlines);
        }
    }

    private CatalystEval fallbackKeywordEval(List<String> headlines) {
        String text = String.join(" ", headlines);
        int score = 6;
        List<String> tags = new ArrayList<>();
        Map<String, Integer> kw = new LinkedHashMap<>();
        kw.put("바이오", 6);
        kw.put("아레나", 5);
        kw.put("GTX", 5);
        kw.put("국제업무", 6);
        kw.put("MICE", 5);
        kw.put("복합환승", 5);
        kw.put("재건축", 4);
        kw.put("신통기획", 4);
        kw.put("선도지구", 5);
        kw.put("역세권 개발", 4);

        for (var e : kw.entrySet()) {
            if (text.contains(e.getKey())) {
                score += e.getValue();
                if (tags.size() < 3) tags.add(e.getKey() + " 호재");
            }
        }
        return new CatalystEval(Math.min(20, score), tags, "최신 뉴스 키워드 기반 호재 분석");
    }

    private String cleanHtml(String s) {
        if (s == null || "null".equals(s)) return "";
        return s.replaceAll("<[^>]*>", "")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .trim();
    }

    private record CatalystEval(int score, List<String> tags, String summary) {}
}
