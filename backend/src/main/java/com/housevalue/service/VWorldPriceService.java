package com.housevalue.service;

import com.housevalue.config.HouseValueProperties;
import com.housevalue.domain.AptComplex;
import com.housevalue.repository.AptComplexRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.time.Year;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class VWorldPriceService {

    private final RestClient restClient;
    private final HouseValueProperties props;
    private final AptComplexRepository complexRepository;
    private final ObjectMapper objectMapper;

    private final Map<String, Map<String, Object>> cache = new ConcurrentHashMap<>();

    public Map<String, Object> getOfficialPriceAndTax(Long complexId, Integer targetAreaType) {
        String apiKey = props.getVworld().getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            return Map.of("available", false, "reason", "VWORLD_API_KEY 미설정");
        }

        String cacheKey = complexId + ":" + (targetAreaType != null ? targetAreaType : 84);
        if (cache.containsKey(cacheKey)) {
            return cache.get(cacheKey);
        }

        AptComplex c = complexRepository.findById(complexId).orElse(null);
        if (c == null) {
            return Map.of("available", false, "reason", "단지 정보 없음");
        }

        try {
            String pnu = resolvePnu(c, apiKey.trim());
            if (pnu == null || pnu.length() < 8) {
                return Map.of("available", false, "reason", "지번 PNU 조회 실패");
            }

            int currentYear = Year.now().getValue();
            Map<String, Object> best = null;
            int foundYear = currentYear;

            for (int yr : new int[]{currentYear, currentYear - 1, currentYear - 2}) {
                best = fetchClosestOfficialPrice(pnu, yr, targetAreaType != null ? targetAreaType : 84, apiKey.trim());
                if (best != null) {
                    foundYear = yr;
                    break;
                }
            }

            if (best == null) {
                return Map.of("available", false, "reason", "해당 연도 공시가격 데이터 없음");
            }

            long officialWon = ((Number) best.get("priceWon")).longValue();
            long officialManwon = Math.round(officialWon / 10000.0);
            double matchedArea = ((Number) best.get("areaM2")).doubleValue();
            long estimatedTaxManwon = estimateAnnualPropertyTaxManwon(officialWon);

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("available", true);
            out.put("standardYear", foundYear);
            out.put("officialPriceManwon", officialManwon);
            out.put("matchedAreaM2", Math.round(matchedArea * 10.0) / 10.0);
            out.put("estimatedPropertyTaxManwon", estimatedTaxManwon);
            out.put("pnu", pnu);

            cache.put(cacheKey, out);
            return out;
        } catch (Exception e) {
            log.warn("VWorld official price lookup failed for complexId={}: {}", complexId, e.getMessage());
            return Map.of("available", false, "reason", "공시가격 조회 오류: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private String resolvePnu(AptComplex c, String apiKey) throws Exception {
        String query = (c.getUmdNm() != null ? c.getUmdNm() : "") + " " +
                (c.getJibun() != null && !c.getJibun().isBlank() ? c.getJibun() : c.getAptName());

        URI uri = UriComponentsBuilder.fromUriString("https://api.vworld.kr/req/search")
                .queryParam("service", "search")
                .queryParam("request", "search")
                .queryParam("version", "2.0")
                .queryParam("crs", "EPSG:4326")
                .queryParam("size", 1)
                .queryParam("query", query.trim())
                .queryParam("type", "address")
                .queryParam("category", "parcel")
                .queryParam("format", "json")
                .queryParam("key", apiKey)
                .build()
                .encode()
                .toUri();

        String raw = restClient.get().uri(uri).retrieve().body(String.class);
        if (raw == null || raw.isBlank()) return null;
        Map<String, Object> res = objectMapper.readValue(raw, new TypeReference<>() {});
        if (res == null || !(res.get("response") instanceof Map<?, ?> resp)) return null;
        if (!(resp.get("result") instanceof Map<?, ?> result)) return null;
        if (!(result.get("items") instanceof List<?> items) || items.isEmpty()) return null;
        Object first = items.get(0);
        if (first instanceof Map<?, ?> item && item.get("id") != null) {
            return String.valueOf(item.get("id")).trim();
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> fetchClosestOfficialPrice(String pnu, int stdrYear, int targetArea, String apiKey) throws Exception {
        URI uri = UriComponentsBuilder.fromUriString("https://api.vworld.kr/ned/data/getApartHousingPriceAttr")
                .queryParam("key", apiKey)
                .queryParam("domain", props.getVworld().getDomain())
                .queryParam("pnu", pnu)
                .queryParam("stdrYear", stdrYear)
                .queryParam("format", "json")
                .queryParam("numOfRows", 50)
                .queryParam("pageNo", 1)
                .build()
                .encode()
                .toUri();

        String raw = restClient.get().uri(uri).retrieve().body(String.class);
        if (raw == null || raw.isBlank()) return null;
        Map<String, Object> res = objectMapper.readValue(raw, new TypeReference<>() {});
        if (res == null || !(res.get("apartHousingPrices") instanceof Map<?, ?> root)) return null;
        if (!(root.get("field") instanceof List<?> fields) || fields.isEmpty()) return null;

        Map<String, Object> best = null;
        double bestDiff = Double.MAX_VALUE;

        for (Object obj : fields) {
            if (!(obj instanceof Map<?, ?> f)) continue;
            if (f.get("pblntfPc") == null || f.get("prvuseAr") == null) continue;
            try {
                long priceWon = Long.parseLong(String.valueOf(f.get("pblntfPc")).replace(",", "").trim());
                double areaM2 = Double.parseDouble(String.valueOf(f.get("prvuseAr")).trim());
                if (priceWon <= 0) continue;
                double diff = Math.abs(areaM2 - targetArea);
                if (diff < bestDiff) {
                    bestDiff = diff;
                    best = Map.of("priceWon", priceWon, "areaM2", areaM2);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return best;
    }

    /**
     * 1세대 1주택자 재산세 간이 추정 (공정시장가액비율 45%, 9억 이하 특례세율 + 지방교육세/도시지역분 근사)
     */
    private long estimateAnnualPropertyTaxManwon(long officialPriceWon) {
        double taxBase = officialPriceWon * 0.45;
        double baseTax;
        if (officialPriceWon <= 900_000_000L) {
            // 1주택 특례세율 (0.05% ~ 0.35%)
            if (taxBase <= 60_000_000) baseTax = taxBase * 0.0005;
            else if (taxBase <= 150_000_000) baseTax = 30_000 + (taxBase - 60_000_000) * 0.0010;
            else if (taxBase <= 300_000_000) baseTax = 120_000 + (taxBase - 150_000_000) * 0.0020;
            else baseTax = 420_000 + (taxBase - 300_000_000) * 0.0035;
        } else {
            // 일반세율 (0.1% ~ 0.4%)
            if (taxBase <= 60_000_000) baseTax = taxBase * 0.0010;
            else if (taxBase <= 150_000_000) baseTax = 60_000 + (taxBase - 60_000_000) * 0.0015;
            else if (taxBase <= 300_000_000) baseTax = 195_000 + (taxBase - 150_000_000) * 0.0025;
            else baseTax = 570_000 + (taxBase - 300_000_000) * 0.0040;
        }
        // 지방교육세(20%) + 도시지역분(과세표준 0.14%) 포함 연간 총 납부액 근사
        double totalWon = baseTax * 1.2 + taxBase * 0.0014;
        return Math.max(1L, Math.round(totalWon / 10000.0));
    }
}
