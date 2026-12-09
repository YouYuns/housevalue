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
        long minPrice = Math.round(ceiling * 0.60);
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

        List<RankedComplexRow> dbRows = scoreRepository.findRankedTopComplexes(
                minPrice, maxPrice, areaMin, areaMax, sggPrefix,
                wPrice, wLocation, wProduct, wDefense, wInfra, 10
        );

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
                .budget(budget)
                .milestones(milestones)
                .topComplexes(complexes)
                .build();
    }

    private Double toDouble(java.math.BigDecimal bd) {
        return bd == null ? null : bd.doubleValue();
    }

    private String buildNaverUrl(String keyword) {
        return "https://new.land.naver.com/search?sk=" + URLEncoder.encode(keyword, StandardCharsets.UTF_8);
    }
}
