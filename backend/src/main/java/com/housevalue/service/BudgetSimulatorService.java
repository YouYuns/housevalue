package com.housevalue.service;

import com.housevalue.dto.SimulateRequest;
import com.housevalue.dto.SimulateResponse.BudgetSummary;
import com.housevalue.dto.SimulateResponse.TimelineMilestone;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class BudgetSimulatorService {

    private static final int LOAN_TERM_MONTHS = 360; // 30년 만기
    private static final double DSR_LIMIT = 0.40;    // DSR 40%
    private static final double ACQUISITION_COST_RATE = 0.025; // 취득세 + 중개보수 약 2.5%

    public BudgetSummary calculateBudget(SimulateRequest req, int yearsLater) {
        double rSave = req.getSavingReturnRate() / 100.0;
        double rIncome = req.getIncomeGrowthRate() / 100.0;
        double rHouse = req.getHousePriceGrowthRate() / 100.0;

        // 1. N년 후 보유 현금 (기존 현금 복리 + 월 저축액 복리)
        double futureCash = req.getCashManwon() * Math.pow(1 + rSave, yearsLater);
        if (yearsLater > 0 && req.getMonthlySavingManwon() > 0) {
            double annualSaving = req.getMonthlySavingManwon() * 12.0;
            if (rSave > 0) {
                futureCash += annualSaving * ((Math.pow(1 + rSave, yearsLater) - 1) / rSave);
            } else {
                futureCash += annualSaving * yearsLater;
            }
        }
        long projectedCash = Math.round(futureCash);

        // 2. N년 후 예상 연봉
        long projectedIncome = Math.round(req.getAnnualIncomeManwon() * Math.pow(1 + rIncome, yearsLater));

        // 3. 적용 금리 (정책대출 대상이면 3.3% 우대)
        double annualRate = req.isPolicyLoanEligible()
                ? Math.min(req.getMortgageInterestRate(), 3.3) / 100.0
                : req.getMortgageInterestRate() / 100.0;
        double monthlyRate = annualRate / 12.0;

        // 4. DSR 40% 기반 최대 월 원리금 상환 가능액 -> 최대 대출 원금 역산
        double maxAnnualDebtService = projectedIncome * DSR_LIMIT;
        double existingAnnualDebt = req.getExistingMonthlyDebtManwon() * 12.0;
        double availableMonthlyPayment = Math.max(0, (maxAnnualDebtService - existingAnnualDebt) / 12.0);

        long dsrMaxLoan = Math.round(presentValueOfAnnuity(availableMonthlyPayment, monthlyRate, LOAN_TERM_MONTHS));

        // 5. LTV 기반 최대 매수가 (현금 + 대출 = 집값 + 부대비용)
        double ltv = req.isFirstTimeBuyer() ? 0.80 : 0.70;
        // cash >= price * (1 - ltv + ACQUISITION_COST_RATE)
        long ltvMaxHousePrice = Math.round(projectedCash / (1.0 - ltv + ACQUISITION_COST_RATE));
        long ltvMaxLoan = Math.round(ltvMaxHousePrice * ltv);
        if (req.isFirstTimeBuyer()) {
            ltvMaxLoan = Math.min(ltvMaxLoan, 60000L); // 생애최초 LTV 80% 한도 6억 캡
        }

        long maxLoan = Math.min(dsrMaxLoan, ltvMaxLoan);
        long rawBudget = Math.round((projectedCash + maxLoan) / (1.0 + ACQUISITION_COST_RATE));
        long acquisitionCost = Math.round(rawBudget * ACQUISITION_COST_RATE);

        // 집값 상승 시나리오를 현재 시세 기준으로 환산 (DB 실거래가와 비교하기 위해)
        long effectiveCurrentCeiling = Math.round(rawBudget / Math.pow(1 + rHouse, yearsLater));

        long actualLoanForMax = Math.max(0, rawBudget + acquisitionCost - projectedCash);
        long monthlyPayment = calculateMonthlyPayment(actualLoanForMax, annualRate, LOAN_TERM_MONTHS);
        double monthlyIncome = projectedIncome / 12.0;
        double paymentRatio = monthlyIncome > 0 ? Math.round((monthlyPayment / monthlyIncome) * 1000.0) / 10.0 : 0.0;

        String rule = (req.isPolicyLoanEligible() ? "정책대출 우대(3.3%) · " : String.format("주담대 %.1f%% · ", annualRate * 100))
                + (req.isFirstTimeBuyer() ? "생애최초 LTV 80%" : "일반 LTV 70%")
                + " · DSR 40%";

        return BudgetSummary.builder()
                .yearsLater(yearsLater)
                .projectedCashManwon(projectedCash)
                .projectedAnnualIncomeManwon(projectedIncome)
                .maxLoanManwon(maxLoan)
                .acquisitionCostManwon(acquisitionCost)
                .maxPurchaseBudgetManwon(rawBudget)
                .effectiveCurrentPriceCeilingManwon(effectiveCurrentCeiling)
                .estimatedMonthlyPaymentManwon(monthlyPayment)
                .monthlyPaymentToIncomeRatio(paymentRatio)
                .appliedLoanRule(rule)
                .build();
    }

    public List<TimelineMilestone> buildMilestones(SimulateRequest req) {
        return List.of(0, 1, 3, 5).stream()
                .map(y -> {
                    BudgetSummary b = calculateBudget(req, y);
                    return TimelineMilestone.builder()
                            .yearsLater(y)
                            .projectedCashManwon(b.getProjectedCashManwon())
                            .maxPurchaseBudgetManwon(b.getMaxPurchaseBudgetManwon())
                            .effectiveCurrentPriceCeilingManwon(b.getEffectiveCurrentPriceCeilingManwon())
                            .targetZoneHint(resolveZoneHint(b.getEffectiveCurrentPriceCeilingManwon()))
                            .build();
                })
                .toList();
    }

    public long calculateMonthlyPayment(long principalManwon, double annualRate, int months) {
        if (principalManwon <= 0) return 0;
        double r = annualRate / 12.0;
        if (r <= 0) return Math.round((double) principalManwon / months);
        double factor = Math.pow(1 + r, months);
        return Math.round(principalManwon * (r * factor) / (factor - 1));
    }

    private double presentValueOfAnnuity(double monthlyPayment, double monthlyRate, int months) {
        if (monthlyPayment <= 0) return 0;
        if (monthlyRate <= 0) return monthlyPayment * months;
        return monthlyPayment * (1 - Math.pow(1 + monthlyRate, -months)) / monthlyRate;
    }

    private String resolveZoneHint(long currentPriceManwon) {
        if (currentPriceManwon >= 120000) return "서울 핵심지(마용성·강남권 소형)";
        if (currentPriceManwon >= 85000) return "서울 주요지(강동·동작·성북·분당권)";
        if (currentPriceManwon >= 60000) return "서울 중저가(노도강·금관구) · 경기 핵심(수원·용인)";
        if (currentPriceManwon >= 40000) return "경기 신도시 · 인천 핵심 역세권";
        return "수도권 외곽 · 지방 광역시 역세권";
    }
}
