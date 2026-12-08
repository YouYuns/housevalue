package com.housevalue.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
public class SimulateRequest {
    /** 현재 보유 현금 (만원, 예: 10000 = 1억) */
    @Min(0)
    private long cashManwon = 10000;

    /** 세전 연봉 (만원, 예: 6000 = 6천만원) */
    @Min(0)
    private long annualIncomeManwon = 6000;

    /** 기존 대출 월 원리금 상환액 (만원) */
    @Min(0)
    private long existingMonthlyDebtManwon = 0;

    /** 월 저축 가능액 (만원) */
    @Min(0)
    private long monthlySavingManwon = 150;

    /** 몇 년 후 시뮬레이션 (0 ~ 10년) */
    @Min(0)
    @Max(10)
    private int yearsLater = 0;

    /** 연 집값 상승률 시나리오 (%, 예: 0, 2, 4) */
    private double housePriceGrowthRate = 2.0;

    /** 연 예적금/투자 수익률 (%) */
    private double savingReturnRate = 3.5;

    /** 연봉 상승률 (%) */
    private double incomeGrowthRate = 3.0;

    /** 주담대 예상 금리 (%) */
    private double mortgageInterestRate = 4.2;

    /** 생애최초 주택구입 여부 (LTV 80% 적용) */
    private boolean firstTimeBuyer = true;

    /** 신혼/신생아특례 여부 (정책대출 우대금리 적용) */
    private boolean policyLoanEligible = false;

    /** 성향 모드: "RESIDENCE" (실거주) 또는 "INVESTMENT" (가치 상승/갈아타기) */
    private String mode = "RESIDENCE";

    /** 희망 평형 필터: "ALL", "59", "84", "101+" */
    private String areaFilter = "ALL";

    /** 지역 필터 (시군구 앞 2자리, 예: "11"=서울, "41"=경기, null/""=전체) */
    private String regionPrefix = "";
}
