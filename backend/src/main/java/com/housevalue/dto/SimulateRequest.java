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

    /** 적용 대출 정책 코드: AUTO, NEWBORN_SPECIAL, NEWLYWED_DIDIMDOL, FIRST_HOME_DIDIMDOL, BOGEUMJARI, STANDARD_MORTGAGE */
    private String loanPolicyCode = "AUTO";

    /** 성향 모드: "RESIDENCE" (실거주) 또는 "INVESTMENT" (가치 상승/갈아타기) */
    private String mode = "RESIDENCE";

    /** 희망 평형 필터: "ALL", "59", "84", "101+" */
    private String areaFilter = "ALL";

    /** 지역 필터 (시군구 앞 2자리, 예: "11"=서울, "41"=경기, null/""=전체) */
    private String regionPrefix = "";

    /** 최소 세대수 필터 (0=전체, 300, 500, 1000) */
    private int minHouseholds = 0;

    /** 최대 지하철역 거리(m) 필터 (0=전체, 400=도보5분, 800=도보10분, 1200=도보15분) */
    private int maxSubwayDistM = 0;

    /** 최소 세대당 주차대수 필터 (0.0=전체, 1.0, 1.2, 1.5) */
    private double minParking = 0.0;

    /** 최대 건축 연식(년) 필터 (0=전체, 10=신축, 20=20년이내) */
    private int maxBuildAge = 0;

    /** 초품아(초등학교 400m 이내)만 보기 */
    private boolean elemOnly = false;

    /** 내 직장 위치 키워드 (예: "마곡", "강남역", "여의도", "가산디지털단지", "판교" 등) */
    private String workplaceQuery = "";

    /** 직장 좌표 (직접 전달 시 우선 사용, 미전달 시 workplaceQuery를 카카오 API/프리셋으로 변환) */
    private Double workplaceLat;
    private Double workplaceLng;
}
