package com.housevalue.service;

import com.housevalue.dto.SimulateRequest;
import com.housevalue.dto.SimulateResponse;
import com.housevalue.dto.SimulateResponse.BudgetSummary;
import com.housevalue.dto.SimulateResponse.RankedComplexDto;
import com.housevalue.dto.SimulateResponse.TimelineMilestone;
import com.housevalue.repository.AptAreaScoreRepository;
import com.housevalue.repository.AptAreaScoreRepository.RankedComplexRow;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecommendationService {

    private final BudgetSimulatorService budgetService;
    private final AptAreaScoreRepository scoreRepository;
    private final AiBriefingService aiBriefingService;

    public SimulateResponse simulate(SimulateRequest req) {
        BudgetSummary budget = budgetService.calculateBudget(req, req.getYearsLater());
        List<TimelineMilestone> milestones = budgetService.buildMilestones(req);

        long ceiling = Math.max(15000L, budget.getEffectiveCurrentPriceCeilingManwon());
        long minPrice = Math.round(ceiling * 0.72);
        long maxPrice = Math.round(ceiling * 1.05);

        Integer areaMin = null;
        Integer areaMax = null;
        if ("59".equals(req.getAreaFilter())) {
            areaMin = 45;
            areaMax = 65;
        } else if ("84".equals(req.getAreaFilter())) {
            areaMin = 70;
            areaMax = 92;
        } else if ("101+".equals(req.getAreaFilter())) {
            areaMin = 95;
        }

        String sggPrefix = (req.getRegionPrefix() != null && !req.getRegionPrefix().isBlank())
                ? req.getRegionPrefix().trim() + "%"
                : null;

        boolean isInvestment = "INVESTMENT".equalsIgnoreCase(req.getMode());
        double wPrice = isInvestment ? 0.30 : 0.20;
        double wLocation = isInvestment ? 0.25 : 0.35;
        double wProduct = isInvestment ? 0.25 : 0.20;
        double wDefense = isInvestment ? 0.15 : 0.10;
        double wInfra = isInvestment ? 0.05 : 0.15;

        double growthFactor = Math.pow(1 + req.getHousePriceGrowthRate() / 100.0, req.getYearsLater());
        double annualRate = (req.isPolicyLoanEligible()
                ? Math.min(req.getMortgageInterestRate(), 3.3)
                : req.getMortgageInterestRate()) / 100.0;

        List<RankedComplexRow> dbRows = List.of();
        try {
            dbRows = scoreRepository.findRankedTopComplexes(
                    minPrice, maxPrice, areaMin, areaMax, sggPrefix,
                    wPrice, wLocation, wProduct, wDefense, wInfra, 10
            );
        } catch (Exception e) {
            log.warn("DB query failed (likely unconfigured DB_PASSWORD), falling back to sample preview: {}", e.getMessage());
        }

        if (!dbRows.isEmpty()) {
            AtomicInteger rankCounter = new AtomicInteger(1);
            List<RankedComplexDto> complexes = dbRows.stream().map(row -> {
                long projectedPrice = Math.round(row.getRecentAvgPrice() * growthFactor);
                long neededLoan = Math.max(0, Math.round(projectedPrice * 1.025) - budget.getProjectedCashManwon());
                long monthlyPay = budgetService.calculateMonthlyPayment(neededLoan, annualRate, 360);

                String briefing = (row.getAiSummary() != null && !row.getAiSummary().isBlank())
                        ? row.getAiSummary()
                        : aiBriefingService.generateBriefing(
                        row.getAptName(), row.getUmdNm(), row.getAreaType(),
                        row.getRecentAvgPrice(),
                        toDouble(row.getDropRateFromPeak()),
                        toDouble(row.getJeonseRatio()),
                        row.getTotalHouseholds(), row.getBuildYear(),
                        toDouble(row.getParkingPerHousehold()),
                        row.getNearestSubwayName(), row.getNearestSubwayDistM()
                );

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
                        .nearestSubwayName(row.getNearestSubwayName())
                        .nearestSubwayDistM(row.getNearestSubwayDistM())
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
                        .estimatedMonthlyPaymentManwon(monthlyPay)
                        .aiBriefing(briefing)
                        .naverSearchUrl(buildNaverUrl(row.getUmdNm() + " " + row.getAptName()))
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

        // DB에 실거래가가 아직 적재되지 않은 초기 상태에서는 샘플 미리보기 제공
        List<RankedComplexDto> sampleList = buildSamplePreview(
                minPrice, maxPrice, areaMin, areaMax, req.getRegionPrefix(),
                wPrice, wLocation, wProduct, wDefense, wInfra,
                growthFactor, budget.getProjectedCashManwon(), annualRate
        );

        return SimulateResponse.builder()
                .dataSource("SAMPLE_PREVIEW")
                .budget(budget)
                .milestones(milestones)
                .topComplexes(sampleList)
                .build();
    }

    private List<RankedComplexDto> buildSamplePreview(
            long minPrice, long maxPrice, Integer areaMin, Integer areaMax, String regionPrefix,
            double wPrice, double wLocation, double wProduct, double wDefense, double wInfra,
            double growthFactor, long projectedCash, double annualRate
    ) {
        record Seed(Long id, String name, String sgg, String umd, Short year, int hh, double park, double far,
                    String sub, int subDist, Short area, long price, long peak, long jeonse, int trades,
                    double sp, double sl, double spr, double sd, double si, double lat, double lng) {}

        List<Seed> seeds = List.of(
                new Seed(101L, "상계주공6단지", "11350", "상계동", (short) 1988, 2646, 0.85, 179.0, "노원역", 380, (short) 59, 54000L, 69000L, 28000L, 19, 89, 92, 86, 76, 85, 37.6562, 127.0638),
                new Seed(102L, "관악드림타운", "11620", "봉천동", (short) 2003, 3544, 1.15, 248.0, "숭실대입구역", 720, (short) 59, 63500L, 78000L, 42000L, 24, 86, 76, 82, 88, 84, 37.4926, 126.9532),
                new Seed(103L, "창동주공3단지", "11320", "창동", (short) 1990, 2856, 0.90, 185.0, "창동역", 450, (short) 59, 58000L, 74000L, 31000L, 16, 90, 88, 85, 74, 82, 37.6531, 127.0478),
                new Seed(104L, "e편한세상 금빛그랑메종", "41131", "금광동", (short) 2022, 5320, 1.28, 265.0, "단대오거리역", 520, (short) 59, 69000L, 79000L, 46000L, 31, 80, 84, 94, 91, 88, 37.4455, 127.1636),
                new Seed(105L, "래미안 길음센터피스", "11290", "길음동", (short) 2019, 2352, 1.24, 282.0, "미아사거리역", 320, (short) 59, 94000L, 112000L, 58000L, 22, 83, 94, 93, 86, 90, 37.6114, 127.0281),
                new Seed(106L, "분당 시범한양", "41135", "서현동", (short) 1991, 2419, 1.05, 188.0, "서현역", 420, (short) 59, 108000L, 126000L, 54000L, 18, 82, 92, 90, 78, 92, 37.3812, 127.1290),
                new Seed(107L, "수지 진산마을 삼성5차", "41465", "풍덕천동", (short) 2002, 1054, 1.32, 210.0, "수지구청역", 580, (short) 84, 78000L, 95000L, 52000L, 15, 87, 84, 86, 87, 86, 37.3256, 127.0954),
                new Seed(108L, "영통 황골주공1단지", "41117", "영통동", (short) 1997, 3129, 0.92, 198.0, "청명역", 620, (short) 59, 43500L, 56000L, 29000L, 27, 91, 80, 83, 89, 85, 37.2602, 127.0785),
                new Seed(109L, "동탄역 시범더샵센트럴시티", "41590", "청계동", (short) 2015, 874, 1.45, 195.0, "동탄역", 540, (short) 84, 118000L, 145000L, 62000L, 14, 86, 88, 91, 79, 90, 37.2007, 127.1052),
                new Seed(110L, "구로두산위브", "11530", "구로동", (short) 2006, 660, 1.18, 250.0, "구로디지털단지역", 640, (short) 59, 51000L, 62000L, 36000L, 13, 85, 82, 78, 88, 82, 37.4870, 126.8980),
                new Seed(111L, "마포래미안푸르지오", "11440", "아현동", (short) 2014, 3885, 1.26, 260.0, "애오개역", 310, (short) 59, 148000L, 165000L, 84000L, 28, 76, 96, 95, 89, 94, 37.5565, 126.9548),
                new Seed(112L, "송도 더샵퍼스트파크", "28185", "송도동", (short) 2017, 2597, 1.42, 220.0, "인천대입구역", 590, (short) 84, 89000L, 118000L, 48000L, 21, 92, 82, 93, 80, 91, 37.3879, 126.6391)
        );

        List<Seed> filtered = seeds.stream()
                .filter(s -> s.price() <= maxPrice * 1.15 && s.price() >= minPrice * 0.65)
                .filter(s -> areaMin == null || s.area() >= areaMin)
                .filter(s -> areaMax == null || s.area() <= areaMax)
                .filter(s -> regionPrefix == null || regionPrefix.isBlank() || s.sgg().startsWith(regionPrefix))
                .toList();

        if (filtered.isEmpty()) {
            filtered = seeds.stream()
                    .sorted(Comparator.comparingLong(s -> Math.abs(s.price() - maxPrice)))
                    .limit(6)
                    .toList();
        }

        AtomicInteger rank = new AtomicInteger(1);
        return filtered.stream()
                .map(s -> {
                    double total = Math.round((s.sp() * wPrice + s.sl() * wLocation + s.spr() * wProduct + s.sd() * wDefense + s.si() * wInfra) * 10.0) / 10.0;
                    double dropRate = Math.round(((s.peak() - s.price()) / (double) s.peak()) * 1000.0) / 10.0;
                    double jRatio = Math.round((s.jeonse() / (double) s.price()) * 1000.0) / 10.0;
                    long projectedPrice = Math.round(s.price() * growthFactor);
                    long neededLoan = Math.max(0, Math.round(projectedPrice * 1.025) - projectedCash);
                    long monthlyPay = budgetService.calculateMonthlyPayment(neededLoan, annualRate, 360);
                    String briefing = aiBriefingService.generateBriefing(
                            s.name(), s.umd(), s.area(), s.price(), dropRate, jRatio,
                            s.hh(), s.year(), s.park(), s.sub(), s.subDist()
                    );
                    return RankedComplexDto.builder()
                            .complexId(s.id())
                            .aptName(s.name())
                            .sggCd(s.sgg())
                            .umdNm(s.umd())
                            .buildYear(s.year())
                            .totalHouseholds(s.hh())
                            .parkingPerHousehold(s.park())
                            .far(s.far())
                            .nearestSubwayName(s.sub())
                            .nearestSubwayDistM(s.subDist())
                            .areaType(s.area())
                            .recentAvgPriceManwon(s.price())
                            .projectedPriceManwon(projectedPrice)
                            .peakPrice5yManwon(s.peak())
                            .dropRateFromPeak(dropRate)
                            .recentJeonseAvgManwon(s.jeonse())
                            .jeonseRatio(jRatio)
                            .tradeCount6m(s.trades())
                            .scorePrice(s.sp())
                            .scoreLocation(s.sl())
                            .scoreProduct(s.spr())
                            .scoreDefense(s.sd())
                            .scoreInfra(s.si())
                            .totalScore(total)
                            .estimatedMonthlyPaymentManwon(monthlyPay)
                            .aiBriefing(briefing)
                            .naverSearchUrl(buildNaverUrl(s.umd() + " " + s.name()))
                            .lat(s.lat())
                            .lng(s.lng())
                            .build();
                })
                .sorted(Comparator.comparingDouble(RankedComplexDto::getTotalScore).reversed())
                .limit(10)
                .peek(dto -> dto.setRank(rank.getAndIncrement()))
                .toList();
    }

    private Double toDouble(java.math.BigDecimal bd) {
        return bd == null ? null : bd.doubleValue();
    }

    private String buildNaverUrl(String keyword) {
        return "https://new.land.naver.com/search?sk=" + URLEncoder.encode(keyword, StandardCharsets.UTF_8);
    }
}
