package com.housevalue.service;

import com.housevalue.dto.SimulateRequest;
import com.housevalue.dto.SimulateResponse.BudgetSummary;
import com.housevalue.dto.SimulateResponse.TimelineMilestone;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class BudgetSimulatorService {

    private static final int LOAN_TERM_MONTHS = 360; // 30년 만기
    private static final double DSR_LIMIT = 0.40;    // 시중은행 DSR 40%
    private static final double POLICY_DTI_LIMIT = 0.60; // 신생아 특례·디딤돌 DTI 60%
    private static final long POLICY_MAX_LOAN = 50000L;  // 신생아 특례 최대 5억
    private static final long POLICY_MAX_HOUSE_PRICE = 90000L; // 신생아 특례 주택가액 상한 9억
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

        // 3. 적용 금리 & 소득 상환 한도 (신생아 특례/정책대출 vs 일반 주담대)
        boolean isPolicy = req.isPolicyLoanEligible();
        double annualRate = isPolicy
                ? Math.min(req.getMortgageInterestRate(), 2.9) / 100.0
                : req.getMortgageInterestRate() / 100.0;
        double monthlyRate = annualRate / 12.0;

        double incomeRatioLimit = isPolicy ? POLICY_DTI_LIMIT : DSR_LIMIT;
        double maxAnnualDebtService = projectedIncome * incomeRatioLimit;
        double existingAnnualDebt = req.getExistingMonthlyDebtManwon() * 12.0;
        double availableMonthlyPayment = Math.max(0, (maxAnnualDebtService - existingAnnualDebt) / 12.0);

        long incomeMaxLoan = Math.round(presentValueOfAnnuity(availableMonthlyPayment, monthlyRate, LOAN_TERM_MONTHS));

        // 4. LTV 기반 최대 대출
        double ltv = req.isFirstTimeBuyer() ? 0.80 : 0.70;
        long ltvMaxHousePrice = Math.round(projectedCash / (1.0 - ltv + ACQUISITION_COST_RATE));
        long ltvMaxLoan = Math.round(ltvMaxHousePrice * ltv);

        if (isPolicy) {
            ltvMaxLoan = Math.min(ltvMaxLoan, POLICY_MAX_LOAN); // 신생아 특례 최대 5억
        } else if (req.isFirstTimeBuyer()) {
            ltvMaxLoan = Math.min(ltvMaxLoan, 60000L); // 생애최초 일반 주담대 한도 6억
        }

        long maxLoan = Math.min(incomeMaxLoan, ltvMaxLoan);
        long rawBudget = Math.round((projectedCash + maxLoan) / (1.0 + ACQUISITION_COST_RATE));

        // 신생아 특례대출은 9억 이하 주택 대상 (단, 현금이 충분해 9억 초과 시 일반 주담대 병행 가능하므로 정책대출 한도만 5억 적용)
        if (isPolicy && rawBudget > POLICY_MAX_HOUSE_PRICE && projectedCash < 45000L) {
            rawBudget = POLICY_MAX_HOUSE_PRICE;
        }

        long acquisitionCost = Math.round(rawBudget * ACQUISITION_COST_RATE);
        long effectiveCurrentCeiling = Math.round(rawBudget / Math.pow(1 + rHouse, yearsLater));

        long actualLoanForMax = Math.max(0, Math.min(maxLoan, rawBudget + acquisitionCost - projectedCash));
        long monthlyPayment = calculateMonthlyPayment(actualLoanForMax, annualRate, LOAN_TERM_MONTHS);
        double monthlyIncome = projectedIncome / 12.0;
        double paymentRatio = monthlyIncome > 0 ? Math.round((monthlyPayment / monthlyIncome) * 1000.0) / 10.0 : 0.0;

        String rule = isPolicy
                ? String.format("신생아·특례대출(연 %.1f%% · 최대 5억 · 9억 이하 · DTI 60%%)", annualRate * 100)
                : String.format("주담대 %.1f%% · %s · DSR 40%%",
                        annualRate * 100,
                        req.isFirstTimeBuyer() ? "생애최초 LTV 80%" : "일반 LTV 70%");

        return BudgetSummary.builder()
                .yearsLater(yearsLater)
                .projectedCashManwon(projectedCash)
                .projectedAnnualIncomeManwon(projectedIncome)
                .maxLoanManwon(actualLoanForMax)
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
