package com.housevalue.service;

import com.housevalue.config.HouseValueProperties;
import com.housevalue.dto.SimulateRequest;
import com.housevalue.dto.SimulateResponse;
import com.housevalue.dto.SimulateResponse.BudgetSummary;
import com.housevalue.dto.SimulateResponse.RankedComplexDto;
import com.housevalue.dto.SimulateResponse.TimelineMilestone;
import com.housevalue.repository.AptAreaScoreRepository;
import com.housevalue.repository.AptAreaScoreRepository.RankedComplexRow;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecommendationService {

    private final BudgetSimulatorService budgetService;
    private final AptAreaScoreRepository scoreRepository;
    private final AiBriefingService aiBriefingService;
    private final RestClient restClient;
    private final HouseValueProperties props;

    private static final Map<String, double[]> WORKPLACE_PRESETS = Map.ofEntries(
            Map.entry("강남", new double[]{37.4979, 127.0276}),
            Map.entry("강남역", new double[]{37.4979, 127.0276}),
            Map.entry("여의도", new double[]{37.5216, 126.9242}),
            Map.entry("광화문", new double[]{37.5759, 126.9769}),
            Map.entry("종로", new double[]{37.5704, 126.9922}),
            Map.entry("시청", new double[]{37.5657, 126.9769}),
            Map.entry("판교", new double[]{37.3948, 127.1112}),
            Map.entry("마곡", new double[]{37.5658, 126.8276}),
            Map.entry("마곡나루", new double[]{37.5658, 126.8276}),
            Map.entry("가산", new double[]{37.4810, 126.8826}),
            Map.entry("구로", new double[]{37.4853, 126.9014}),
            Map.entry("가산디지털단지", new double[]{37.4810, 126.8826}),
            Map.entry("가산·구로", new double[]{37.4810, 126.8826}),
            Map.entry("성수", new double[]{37.5446, 127.0560}),
            Map.entry("잠실", new double[]{37.5133, 127.1001}),
            Map.entry("상암", new double[]{37.5792, 126.8901}),
            Map.entry("DMC", new double[]{37.5766, 126.8990})
    );

    private final Map<String, double[]> workplaceGeoCache = new ConcurrentHashMap<>();

    public SimulateResponse simulate(SimulateRequest req) {
        BudgetSummary budget = budgetService.calculateBudget(req, req.getYearsLater());
        List<TimelineMilestone> milestones = budgetService.buildMilestones(req);

        long ceiling = Math.max(15000L, budget.getEffectiveCurrentPriceCeilingManwon());
        long minPrice = Math.round(ceiling * 0.68);
        long maxPrice = Math.round(ceiling * 1.05);

        // 기본 추천: 10평대(25㎡~) ~ 30평대(94㎡) 아파트
        int areaMin = 25;
        int areaMax = 94;
        String af = req.getAreaFilter();
        if ("39".equals(af) || "45".equals(af)) {
            areaMin = 20;
            areaMax = 44;
        } else if ("49".equals(af)) {
            areaMin = 45;
            areaMax = 54;
        } else if ("59".equals(af)) {
            areaMin = 55;
            areaMax = 67;
        } else if ("20s".equals(af)) {
            areaMin = 45;
            areaMax = 67;
        } else if ("74".equals(af)) {
            areaMin = 68;
            areaMax = 78;
        } else if ("84".equals(af)) {
            areaMin = 68;
            areaMax = 94;
        } else if ("101+".equals(af)) {
            areaMin = 95;
            areaMax = 9999;
        }
        // 신생아·특례대출은 전용 85㎡ 이하 주택 대상
        if (req.isPolicyLoanEligible() && !"101+".equals(af)) {
            areaMax = Math.min(areaMax, 85);
        }

        String sggPrefix = (req.getRegionPrefix() != null && !req.getRegionPrefix().isBlank())
                ? req.getRegionPrefix().trim() + "%"
                : "%";

        // 5대 맞춤 목적별 가중치 (+ SQL 목적별 전용 가점/감점):
        // 1) RESIDENCE  (쾌적한 실거주):      상품32 · 입지30 · 학군20 · 저평가10 · 방어8
        // 2) STEP_UP    (갈아타기·환금성):    방어28 · 입지30 · 상품22 · 저평가12 · 학군8
        // 3) FAMILY_EDU (아이·학군 우선):     학군38 · 상품24 · 입지20 · 방어10 · 저평가8
        // 4) COMMUTE    (출퇴근·역세권):      입지50 · 상품20 · 학군12 · 저평가10 · 방어8
        // 5) INVESTMENT (미래가치·재건축):    저평가30 · 입지28 · 상품22 · 방어15 · 학군5
        String mode = req.getMode() != null ? req.getMode().toUpperCase() : "RESIDENCE";
        double wPrice, wLocation, wProduct, wDefense, wInfra;
        switch (mode) {
            case "STEP_UP" -> {
                wPrice = 0.12; wLocation = 0.30; wProduct = 0.22; wDefense = 0.28; wInfra = 0.08;
            }
            case "INVESTMENT" -> {
                wPrice = 0.30; wLocation = 0.28; wProduct = 0.22; wDefense = 0.15; wInfra = 0.05;
            }
            case "FAMILY_EDU" -> {
                wPrice = 0.08; wLocation = 0.20; wProduct = 0.24; wDefense = 0.10; wInfra = 0.38;
            }
            case "COMMUTE" -> {
                wPrice = 0.10; wLocation = 0.50; wProduct = 0.20; wDefense = 0.08; wInfra = 0.12;
            }
            default -> {
                mode = "RESIDENCE";
                wPrice = 0.10; wLocation = 0.30; wProduct = 0.32; wDefense = 0.08; wInfra = 0.20;
            }
        }

        double growthFactor = Math.pow(1 + req.getHousePriceGrowthRate() / 100.0, req.getYearsLater());
        double annualRate = (req.isPolicyLoanEligible()
                ? Math.min(req.getMortgageInterestRate(), 3.3)
                : req.getMortgageInterestRate()) / 100.0;

        int currentYear = Year.now().getValue();
        int minBuildYear = req.getMaxBuildAge() > 0 ? (currentYear - req.getMaxBuildAge()) : 0;

        // 내 직장 위치 좌표 해석 (프리셋 -> 카카오 키워드 검색 캐싱)
        double[] workCoord = resolveWorkplaceCoords(req);
        double workLat = workCoord != null ? workCoord[0] : 0.0;
        double workLng = workCoord != null ? workCoord[1] : 0.0;
        double workWeight = "COMMUTE".equals(mode) ? 1.5 : 1.0;

        List<RankedComplexRow> dbRows = scoreRepository.findRankedTopComplexes(
                minPrice, maxPrice, areaMin, areaMax, sggPrefix,
                req.getMinHouseholds(),
                req.getMaxSubwayDistM(),
                req.getMinParking(),
                minBuildYear,
                req.isElemOnly(),
                wPrice, wLocation, wProduct, wDefense, wInfra, mode,
                workLat, workLng, workWeight, 10
        );

        // 조건이 너무 빡빡해서 5개 미만이면, 예산 상한 내에서 단계적으로 세부 필터를 완화해 최소 TOP 5 보장
        if (dbRows.size() < 5) {
            dbRows = scoreRepository.findRankedTopComplexes(
                    0L, maxPrice, areaMin, areaMax, sggPrefix,
                    0, 0, 0.0, 0, false,
                    wPrice, wLocation, wProduct, wDefense, wInfra, mode,
                    workLat, workLng, workWeight, 10
            );
        }
        if (dbRows.size() < 5) {
            dbRows = scoreRepository.findRankedTopComplexes(
                    0L, maxPrice, 20, 9999, sggPrefix,
                    0, 0, 0.0, 0, false,
                    wPrice, wLocation, wProduct, wDefense, wInfra, mode,
                    workLat, workLng, workWeight, 10
            );
        }
        if (dbRows.size() < 5 && !"%".equals(sggPrefix)) {
            dbRows = scoreRepository.findRankedTopComplexes(
                    0L, maxPrice, 20, 9999, "%",
                    0, 0, 0.0, 0, false,
                    wPrice, wLocation, wProduct, wDefense, wInfra, mode,
                    workLat, workLng, workWeight, 10
            );
        }

        AtomicInteger rankCounter = new AtomicInteger(1);
        AtomicInteger llmBudget = new AtomicInteger(3); // 요청당 미캐싱 상위 3개만 Gemini 호출 후 DB 캐싱

        List<RankedComplexDto> complexes = dbRows.stream().map(row -> {
            long projectedPrice = Math.round(row.getRecentAvgPrice() * growthFactor);
            long neededLoan = Math.max(0, Math.round(projectedPrice * 1.025) - budget.getProjectedCashManwon());
            long monthlyPay = budgetService.calculateMonthlyPayment(neededLoan, annualRate, 360);

            List<String> catalysts = buildCatalystTags(row, currentYear);
            Integer catDist = (row.getNearestCatalystDistM() != null && row.getNearestCatalystDistM() <= 2000)
                    ? row.getNearestCatalystDistM()
                    : null;
            String catName = catDist != null ? row.getNearestCatalystName() : null;

            boolean hasCachedSummary = row.getAiSummary() != null && !row.getAiSummary().isBlank();
            String briefing;
            if (hasCachedSummary) {
                briefing = row.getAiSummary();
            } else {
                // 즉시 규칙 기반 요약 반환(응답 지연 0ms) + 상위 3개는 백그라운드 비동기로 Gemini 캐싱
                if (llmBudget.getAndDecrement() > 0) {
                    aiBriefingService.generateAndCacheBriefingAsync(
                            row.getScoreId(),
                            row.getAptName(), row.getUmdNm(), row.getAreaType(),
                            row.getRecentAvgPrice(),
                            toDouble(row.getDropRateFromPeak()),
                            toDouble(row.getJeonseRatio()),
                            row.getTotalHouseholds(), row.getBuildYear(),
                            toDouble(row.getParkingPerHousehold()),
                            row.getNearestSubwayName(), row.getNearestSubwayDistM(),
                            catalysts
                    );
                }
                briefing = aiBriefingService.generateBriefing(
                        row.getScoreId(), false,
                        row.getAptName(), row.getUmdNm(), row.getAreaType(),
                        row.getRecentAvgPrice(),
                        toDouble(row.getDropRateFromPeak()),
                        toDouble(row.getJeonseRatio()),
                        row.getTotalHouseholds(), row.getBuildYear(),
                        toDouble(row.getParkingPerHousehold()),
                        row.getNearestSubwayName(), row.getNearestSubwayDistM(),
                        catalysts
                );
            }

            List<String> sourcesUsed = new ArrayList<>();
            sourcesUsed.add("국토부 실거래");
            if (row.getNearestSubwayDistM() != null) sourcesUsed.add("역세권·학군 GIS");
            if (row.getTotalHouseholds() != null && row.getTotalHouseholds() > 0) sourcesUsed.add("세대수·단지정보");
            if (row.getRecentJeonseAvg() != null || (row.getTradeCount6m() != null && row.getTradeCount6m() >= 2)) sourcesUsed.add("전세·거래량");
            if (row.getAcademyCount1km() != null) sourcesUsed.add("카카오 상권·학원가");
            if (row.getAiCatalystTags() != null && !row.getAiCatalystTags().isBlank()) sourcesUsed.add("AI 실시간 뉴스");
            int confidencePct = (int) Math.round((sourcesUsed.size() / 6.0) * 100);

            return RankedComplexDto.builder()
                    .rank(rankCounter.getAndIncrement())
                    .complexId(row.getComplexId())
                    .aptName(row.getAptName())
                    .sggCd(row.getSggCd())
                    .umdNm(row.getUmdNm())
                    .roadAddress(row.getRoadAddress())
                    .buildYear(row.getBuildYear())
                    .totalHouseholds(row.getTotalHouseholds())
                    .parkingPerHousehold(toDouble(row.getParkingPerHousehold()))
                    .far(toDouble(row.getFar()))
                    .hallType(row.getHallType())
                    .undergroundParkingRatio(toDouble(row.getUndergroundParkingRatio()))
                    .evChargerCount(row.getEvChargerCount())
                    .nearestSubwayName(row.getNearestSubwayName())
                    .nearestSubwayDistM(row.getNearestSubwayDistM())
                    .nearestElemDistM(row.getNearestElemDistM())
                    .nearestCatalystName(catName)
                    .nearestCatalystDistM(catDist)
                    .catalystTags(catalysts)
                    .latestDealYm(row.getLatestDealYm())
                    .areaType(row.getAreaType())
                    .recentAvgPriceManwon(row.getRecentAvgPrice())
                    .projectedPriceManwon(projectedPrice)
                    .peakPrice5yManwon(row.getPeakPrice5y())
                    .dropRateFromPeak(toDouble(row.getDropRateFromPeak()))
                    .recentJeonseAvgManwon(row.getRecentJeonseAvg())
                    .jeonseRatio(toDouble(row.getJeonseRatio()))
                    .tradeCount6m(row.getTradeCount6m())
                    .scorePrice(toDouble(row.getScorePrice()))
                    .scoreLocation(toDouble(row.getScoreLocation()))
                    .scoreProduct(toDouble(row.getScoreProduct()))
                    .scoreDefense(toDouble(row.getScoreDefense()))
                    .scoreInfra(toDouble(row.getScoreInfra()))
                    .totalScore(toDouble(row.getTotalScore()))
                    .avmPredictedPriceManwon(row.getAvmPredictedPrice())
                    .avmUndervaluedPct(toDouble(row.getAvmUndervaluedPct()))
                    .estimatedMonthlyPaymentManwon(monthlyPay)
                    .aiBriefing(briefing)
                    .aiCatalystSummary(row.getAiCatalystSummary())
                    .dataConfidencePct(confidencePct)
                    .dataSourcesUsed(sourcesUsed)
                    .naverSearchUrl(buildNaverUrl(row.getUmdNm() + " " + row.getAptName()))
                    .workDistM(row.getWorkDistM())
                    .estimatedCommuteMin(row.getWorkDistM() != null
                            ? Math.max(10, (int) Math.round(10 + row.getWorkDistM() / 380.0))
                            : null)
                    .lat(row.getLat())
                    .lng(row.getLng())
                    .build();
        }).toList();

        return SimulateResponse.builder()
                .dataSource("LIVE_DB")
                .budget(budget)
                .milestones(milestones)
                .topComplexes(complexes)
                .build();
    }

    /** 아파트 단지명·동 이름으로 직접 조회 (최대 12개 평형) */
    public List<RankedComplexDto> searchComplexesByName(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) return List.of();
        String cleaned = rawQuery.replaceAll("\\s+", "").trim();
        if (cleaned.length() < 2) return List.of();

        List<RankedComplexRow> rows = scoreRepository.searchComplexesByKeyword(
                "%" + cleaned + "%",
                cleaned + "%",
                12
        );
        int currentYear = Year.now().getValue();
        AtomicInteger rankCounter = new AtomicInteger(1);
        return rows.stream().map(row -> {
            int rank = rankCounter.getAndIncrement();
            long price = row.getRecentAvgPrice() != null ? row.getRecentAvgPrice() : 0L;
            List<String> catalysts = buildCatalystTags(row, currentYear);
            List<String> sourcesUsed = new ArrayList<>();
            sourcesUsed.add("국토부 실거래");
            if (row.getNearestSubwayDistM() != null) sourcesUsed.add("역세권·학군 GIS");
            if (row.getTotalHouseholds() != null && row.getTotalHouseholds() > 0) sourcesUsed.add("세대수·단지정보");
            if (row.getRecentJeonseAvg() != null || (row.getTradeCount6m() != null && row.getTradeCount6m() >= 2)) sourcesUsed.add("전세·거래량");
            if (row.getAcademyCount1km() != null) sourcesUsed.add("카카오 상권·학원가");
            if (row.getAiCatalystTags() != null && !row.getAiCatalystTags().isBlank()) sourcesUsed.add("AI 실시간 뉴스");
            int confidencePct = (int) Math.round((sourcesUsed.size() / 6.0) * 100.0);
            String briefing = (row.getAiSummary() != null && !row.getAiSummary().isBlank())
                    ? row.getAiSummary()
                    : aiBriefingService.generateBriefing(
                            row.getScoreId(), false,
                            row.getAptName(), row.getUmdNm(), row.getAreaType(),
                            row.getRecentAvgPrice(),
                            toDouble(row.getDropRateFromPeak()),
                            toDouble(row.getJeonseRatio()),
                            row.getTotalHouseholds(), row.getBuildYear(),
                            toDouble(row.getParkingPerHousehold()),
                            row.getNearestSubwayName(), row.getNearestSubwayDistM(),
                            catalysts
                    );
            return RankedComplexDto.builder()
                    .rank(rank)
                    .complexId(row.getComplexId())
                    .aptName(row.getAptName())
                    .sggCd(row.getSggCd())
                    .umdNm(row.getUmdNm())
                    .roadAddress(row.getRoadAddress())
                    .buildYear(row.getBuildYear())
                    .totalHouseholds(row.getTotalHouseholds())
                    .parkingPerHousehold(toDouble(row.getParkingPerHousehold()))
                    .far(toDouble(row.getFar()))
                    .hallType(row.getHallType())
                    .undergroundParkingRatio(toDouble(row.getUndergroundParkingRatio()))
                    .evChargerCount(row.getEvChargerCount())
                    .nearestSubwayName(row.getNearestSubwayName())
                    .nearestSubwayDistM(row.getNearestSubwayDistM())
                    .nearestElemDistM(row.getNearestElemDistM())
                    .nearestCatalystName(row.getNearestCatalystName())
                    .nearestCatalystDistM(row.getNearestCatalystDistM())
                    .catalystTags(catalysts)
                    .latestDealYm(row.getLatestDealYm())
                    .areaType(row.getAreaType())
                    .recentAvgPriceManwon(price)
                    .projectedPriceManwon(price)
                    .peakPrice5yManwon(row.getPeakPrice5y())
                    .dropRateFromPeak(toDouble(row.getDropRateFromPeak()))
                    .recentJeonseAvgManwon(row.getRecentJeonseAvg())
                    .jeonseRatio(toDouble(row.getJeonseRatio()))
                    .tradeCount6m(row.getTradeCount6m())
                    .scorePrice(toDouble(row.getScorePrice()))
                    .scoreLocation(toDouble(row.getScoreLocation()))
                    .scoreProduct(toDouble(row.getScoreProduct()))
                    .scoreDefense(toDouble(row.getScoreDefense()))
                    .scoreInfra(toDouble(row.getScoreInfra()))
                    .totalScore(toDouble(row.getTotalScore()))
                    .avmPredictedPriceManwon(row.getAvmPredictedPrice())
                    .avmUndervaluedPct(toDouble(row.getAvmUndervaluedPct()))
                    .estimatedMonthlyPaymentManwon(0L)
                    .aiBriefing(briefing)
                    .aiCatalystSummary(row.getAiCatalystSummary())
                    .dataConfidencePct(confidencePct)
                    .dataSourcesUsed(sourcesUsed)
                    .naverSearchUrl(buildNaverUrl(row.getUmdNm() + " " + row.getAptName()))
                    .lat(row.getLat())
                    .lng(row.getLng())
                    .build();
        }).toList();
    }

    private List<String> buildCatalystTags(RankedComplexRow row, int currentYear) {
        List<String> tags = new ArrayList<>();
        // 1) 네이버 실시간 뉴스 + Gemini AI가 추출한 지역 대형 개발 호재(바이오시티·아레나·복합개발 등)
        if (row.getAiCatalystTags() != null && !row.getAiCatalystTags().isBlank()) {
            for (String t : row.getAiCatalystTags().split(",")) {
                String clean = t.trim();
                if (!clean.isBlank() && tags.size() < 2) {
                    tags.add(clean);
                }
            }
        }
        if (row.getSubwayLineCount() != null) {
            if (row.getSubwayLineCount() >= 3) {
                tags.add("트리플역세권(" + row.getSubwayLineCount() + "노선)");
            } else if (row.getSubwayLineCount() == 2) {
                tags.add("더블역세권(환승)");
            }
        }
        if (row.getNearestCatalystName() != null
                && row.getNearestCatalystDistM() != null
                && row.getNearestCatalystDistM() <= 1500) {
            tags.add("철도호재 · " + row.getNearestCatalystName());
        }
        if (row.getNearestElemDistM() != null && row.getNearestElemDistM() <= 400) {
            tags.add("초품아");
        }
        if (row.getNearestParkName() != null && row.getNearestParkDistM() != null && row.getNearestParkDistM() <= 500) {
            tags.add("공세권 · " + row.getNearestParkName());
        }
        if (row.getBuildYear() != null) {
            int age = currentYear - row.getBuildYear();
            if (age <= 10) {
                tags.add("신축급");
            } else if (age >= 30 && (row.getFar() == null || row.getFar().doubleValue() <= 220.0)) {
                tags.add("재건축 유망");
            }
        }
        if (row.getTotalHouseholds() != null && row.getTotalHouseholds() >= 1000) {
            tags.add("1000세대+ 대단지");
        }
        if (row.getDropRateFromPeak() != null && row.getDropRateFromPeak().doubleValue() >= 15.0) {
            tags.add("전고점 저평가");
        }
        return tags;
    }

    @SuppressWarnings("unchecked")
    private double[] resolveWorkplaceCoords(SimulateRequest req) {
        if (req.getWorkplaceLat() != null && req.getWorkplaceLng() != null
                && req.getWorkplaceLat() != 0.0 && req.getWorkplaceLng() != 0.0) {
            return new double[]{req.getWorkplaceLat(), req.getWorkplaceLng()};
        }
        String q = req.getWorkplaceQuery() != null ? req.getWorkplaceQuery().trim() : "";
        if (q.isBlank()) return null;

        for (var e : WORKPLACE_PRESETS.entrySet()) {
            if (q.equalsIgnoreCase(e.getKey()) || q.contains(e.getKey())) {
                return e.getValue();
            }
        }
        if (workplaceGeoCache.containsKey(q)) {
            return workplaceGeoCache.get(q);
        }

        String kakaoKey = props.getKakao().getRestApiKey();
        if (kakaoKey == null || kakaoKey.isBlank()) return null;
        try {
            URI uri = UriComponentsBuilder.fromUriString("https://dapi.kakao.com/v2/local/search/keyword.json")
                    .queryParam("query", q)
                    .queryParam("size", 1)
                    .build()
                    .encode()
                    .toUri();
            Map<String, Object> res = restClient.get()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, "KakaoAK " + kakaoKey.trim())
                    .retrieve()
                    .body(Map.class);
            if (res != null && res.get("documents") instanceof List<?> docs && !docs.isEmpty()) {
                Map<String, Object> d0 = (Map<String, Object>) docs.get(0);
                double lat = Double.parseDouble(String.valueOf(d0.get("y")));
                double lng = Double.parseDouble(String.valueOf(d0.get("x")));
                double[] coords = new double[]{lat, lng};
                workplaceGeoCache.put(q, coords);
                return coords;
            }
        } catch (Exception e) {
            log.warn("Workplace geocode failed for '{}': {}", q, e.getMessage());
        }
        return null;
    }

    private Double toDouble(java.math.BigDecimal bd) {
        return bd == null ? null : bd.doubleValue();
    }

    private String buildNaverUrl(String keyword) {
        return "https://new.land.naver.com/search?sk=" + URLEncoder.encode(keyword, StandardCharsets.UTF_8);
    }
}
