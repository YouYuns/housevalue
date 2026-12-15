package com.housevalue.service;

import com.housevalue.domain.LoanPolicy;
import com.housevalue.dto.SimulateRequest;
import com.housevalue.dto.SimulateResponse.BudgetSummary;
import com.housevalue.dto.SimulateResponse.TimelineMilestone;
import com.housevalue.repository.LoanPolicyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class BudgetSimulatorService {

    private static final int LOAN_TERM_MONTHS = 360;
    private static final double ACQUISITION_COST_RATE = 0.025;

    private final LoanPolicyRepository policyRepository;

    private static final Map<String, LoanPolicy> DEFAULT_POLICIES = new LinkedHashMap<>();
    static {
        DEFAULT_POLICIES.put("NEWBORN_SPECIAL", LoanPolicy.builder()
                .code("NEWBORN_SPECIAL").name("신생아 특례 디딤돌")
                .annualRate(new BigDecimal("2.90")).maxLoanManwon(40000L).maxHouseManwon(90000L).maxAreaM2(85)
                .ltvFirstTime(new BigDecimal("0.70")).ltvNormal(new BigDecimal("0.70"))
                .incomeRatioLimit(new BigDecimal("0.60")).ratioType("DTI")
                .summary("출산 2년 이내 · 9억 이하 · 최대 4억 · DTI 60%").build());
        DEFAULT_POLICIES.put("NEWLYWED_DIDIMDOL", LoanPolicy.builder()
                .code("NEWLYWED_DIDIMDOL").name("신혼부부 디딤돌")
                .annualRate(new BigDecimal("3.10")).maxLoanManwon(32000L).maxHouseManwon(60000L).maxAreaM2(85)
                .ltvFirstTime(new BigDecimal("0.70")).ltvNormal(new BigDecimal("0.70"))
                .incomeRatioLimit(new BigDecimal("0.60")).ratioType("DTI")
                .summary("혼인 7년 이내 · 6억 이하 · 최대 3.2억 · DTI 60%").build());
        DEFAULT_POLICIES.put("FIRST_HOME_DIDIMDOL", LoanPolicy.builder()
                .code("FIRST_HOME_DIDIMDOL").name("생애최초 디딤돌")
                .annualRate(new BigDecimal("3.20")).maxLoanManwon(24000L).maxHouseManwon(50000L).maxAreaM2(85)
                .ltvFirstTime(new BigDecimal("0.70")).ltvNormal(new BigDecimal("0.70"))
                .incomeRatioLimit(new BigDecimal("0.60")).ratioType("DTI")
                .summary("생애최초 무주택 · 5억 이하 · 최대 2.4억 · DTI 60%").build());
        DEFAULT_POLICIES.put("BOGEUMJARI", LoanPolicy.builder()
                .code("BOGEUMJARI").name("보금자리론")
                .annualRate(new BigDecimal("3.90")).maxLoanManwon(42000L).maxHouseManwon(60000L).maxAreaM2(0)
                .ltvFirstTime(new BigDecimal("0.70")).ltvNormal(new BigDecimal("0.70"))
                .incomeRatioLimit(new BigDecimal("0.60")).ratioType("DTI")
                .summary("6억 이하 · 생애최초 최대 4.2억(일반 3.6억) · DTI 60%").build());
        DEFAULT_POLICIES.put("STANDARD_MORTGAGE", LoanPolicy.builder()
                .code("STANDARD_MORTGAGE").name("시중은행 주담대")
                .annualRate(new BigDecimal("4.20")).maxLoanManwon(60000L).maxHouseManwon(0L).maxAreaM2(0)
                .ltvFirstTime(new BigDecimal("0.70")).ltvNormal(new BigDecimal("0.70"))
                .incomeRatioLimit(new BigDecimal("0.40")).ratioType("DSR")
                .summary("수도권 최대 6억 · LTV 70% · 스트레스 DSR 40%").build());
    }

    public List<LoanPolicy> listPolicies() {
        try {
            List<LoanPolicy> rows = policyRepository.findAll();
            if (!rows.isEmpty()) return rows;
        } catch (Exception e) {
            log.debug("loan_policy table unavailable, using defaults: {}", e.getMessage());
        }
        return List.copyOf(DEFAULT_POLICIES.values());
    }

    public LoanPolicy resolvePolicy(SimulateRequest req) {
        String code = req.getLoanPolicyCode();
        if (code == null || code.isBlank() || "AUTO".equalsIgnoreCase(code)) {
            code = req.isPolicyLoanEligible() ? "NEWBORN_SPECIAL" : "STANDARD_MORTGAGE";
        }
        try {
            LoanPolicy found = policyRepository.findById(code).orElse(null);
            if (found != null) return found;
        } catch (Exception ignored) {
        }
        return DEFAULT_POLICIES.getOrDefault(code, DEFAULT_POLICIES.get("STANDARD_MORTGAGE"));
    }

    public BudgetSummary calculateBudget(SimulateRequest req, int yearsLater) {
        double rSave = req.getSavingReturnRate() / 100.0;
        double rIncome = req.getIncomeGrowthRate() / 100.0;
        double rHouse = req.getHousePriceGrowthRate() / 100.0;

        // 1. N년 후 보유 현금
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

        // 3. 적용 정책 조회 (DB 우선)
        LoanPolicy policy = resolvePolicy(req);
        boolean isStandard = "STANDARD_MORTGAGE".equals(policy.getCode());

        // 정책대출 주택가액 상한(예: 신생아 9억, 디딤돌 5~6억)을 보유 현금만으로 초과하면
        // 정책대출 대상이 아니므로 시중 주담대로 자동 전환해 정확한 금리·한도를 산출
        boolean autoSwitchedToStandard = false;
        long initialHouseCap = policy.getMaxHouseManwon();
        if (!isStandard && initialHouseCap > 0 && projectedCash >= initialHouseCap) {
            policy = DEFAULT_POLICIES.get("STANDARD_MORTGAGE");
            isStandard = true;
            autoSwitchedToStandard = true;
        }

        double annualRatePct = isStandard && req.getMortgageInterestRate() > 0
                ? req.getMortgageInterestRate()
                : policy.getAnnualRate().doubleValue();
        double annualRate = annualRatePct / 100.0;
        double monthlyRate = annualRate / 12.0;

        double incomeLimitRatio = policy.getIncomeRatioLimit().doubleValue();
        double maxAnnualDebtService = projectedIncome * incomeLimitRatio;
        double existingAnnualDebt = req.getExistingMonthlyDebtManwon() * 12.0;
        double availableMonthlyPayment = Math.max(0, (maxAnnualDebtService - existingAnnualDebt) / 12.0);

        long incomeMaxLoan = Math.round(presentValueOfAnnuity(availableMonthlyPayment, monthlyRate, LOAN_TERM_MONTHS));

        double ltv = req.isFirstTimeBuyer()
                ? policy.getLtvFirstTime().doubleValue()
                : policy.getLtvNormal().doubleValue();
        long ltvMaxHousePrice = Math.round(projectedCash / (1.0 - ltv + ACQUISITION_COST_RATE));
        long ltvMaxLoan = Math.round(ltvMaxHousePrice * ltv);

        long policyLoanCap = policy.getMaxLoanManwon();
        if ("BOGEUMJARI".equals(policy.getCode()) && !req.isFirstTimeBuyer()) {
            policyLoanCap = 36000L; // 일반 보금자리론 3.6억
        }
        if (policyLoanCap > 0 && (!isStandard || req.isFirstTimeBuyer())) {
            ltvMaxLoan = Math.min(ltvMaxLoan, policyLoanCap);
        }

        long maxLoan = Math.min(incomeMaxLoan, ltvMaxLoan);
        long rawBudget = Math.round((projectedCash + maxLoan) / (1.0 + ACQUISITION_COST_RATE));

        // 정책대출 주택가액 상한 반영 (단, 사용자가 보유 현금만으로 상한을 크게 넘는 경우 예외 허용)
        long houseCap = policy.getMaxHouseManwon();
        if (houseCap > 0 && rawBudget > houseCap && projectedCash < houseCap) {
            rawBudget = houseCap;
        }

        long acquisitionCost = Math.round(rawBudget * ACQUISITION_COST_RATE);
        long effectiveCurrentCeiling = Math.round(rawBudget / Math.pow(1 + rHouse, yearsLater));

        long actualLoanForMax = Math.max(0, Math.min(maxLoan, rawBudget + acquisitionCost - projectedCash));
        long monthlyPayment = calculateMonthlyPayment(actualLoanForMax, annualRate, LOAN_TERM_MONTHS);
        double monthlyIncome = projectedIncome / 12.0;
        double paymentRatio = monthlyIncome > 0 ? Math.round((monthlyPayment / monthlyIncome) * 1000.0) / 10.0 : 0.0;

        String rule = autoSwitchedToStandard
                ? String.format("시중 주담대 자동전환(%d억 초과 · 연 %.1f%% · DSR %d%%)",
                        initialHouseCap / 10000, annualRatePct, Math.round(incomeLimitRatio * 100))
                : String.format("%s(연 %.1f%% · %s %d%%)",
                        policy.getName(),
                        annualRatePct,
                        policy.getRatioType(),
                        Math.round(incomeLimitRatio * 100));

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
