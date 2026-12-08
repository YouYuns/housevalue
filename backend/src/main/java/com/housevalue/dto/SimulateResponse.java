package com.housevalue.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class SimulateResponse {
    private String dataSource; // "LIVE_DB" or "SAMPLE_PREVIEW"
    private BudgetSummary budget;
    private List<TimelineMilestone> milestones;
    private List<RankedComplexDto> topComplexes;

    @Data
    @Builder
    public static class BudgetSummary {
        private int yearsLater;
        private long projectedCashManwon;
        private long projectedAnnualIncomeManwon;
        private long maxLoanManwon;
        private long acquisitionCostManwon;
        private long maxPurchaseBudgetManwon;
        private long effectiveCurrentPriceCeilingManwon; // 집값 상승률 역산 시 현재 시세 기준 매수 가능 상한
        private long estimatedMonthlyPaymentManwon;
        private double monthlyPaymentToIncomeRatio;
        private String appliedLoanRule;
    }

    @Data
    @Builder
    public static class TimelineMilestone {
        private int yearsLater;
        private long projectedCashManwon;
        private long maxPurchaseBudgetManwon;
        private long effectiveCurrentPriceCeilingManwon;
        private String targetZoneHint;
    }

    @Data
    @Builder
    public static class RankedComplexDto {
        private int rank;
        private Long complexId;
        private String aptName;
        private String sggCd;
        private String umdNm;
        private String roadAddress;
        private Short buildYear;
        private Integer totalHouseholds;
        private Double parkingPerHousehold;
        private Double far;
        private String nearestSubwayName;
        private Integer nearestSubwayDistM;
        private Short areaType;
        private Long recentAvgPriceManwon;
        private Long projectedPriceManwon;
        private Long peakPrice5yManwon;
        private Double dropRateFromPeak;
        private Long recentJeonseAvgManwon;
        private Double jeonseRatio;
        private Integer tradeCount6m;
        private Double scorePrice;
        private Double scoreLocation;
        private Double scoreProduct;
        private Double scoreDefense;
        private Double scoreInfra;
        private Double totalScore;
        private Long estimatedMonthlyPaymentManwon;
        private String aiBriefing;
        private String naverSearchUrl;
        private Double lat;
        private Double lng;
    }
}
