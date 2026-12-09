package com.housevalue.service;

import com.housevalue.dto.SimulateRequest;
import com.housevalue.dto.SimulateResponse.BudgetSummary;
import com.housevalue.repository.LoanPolicyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class BudgetSimulatorServiceTest {

    private BudgetSimulatorService service;

    @BeforeEach
    void setUp() {
        LoanPolicyRepository repo = Mockito.mock(LoanPolicyRepository.class);
        when(repo.findById(anyString())).thenReturn(Optional.empty());
        service = new BudgetSimulatorService(repo);
    }

    @Test
    @DisplayName("6·27 대책 반영: 현금 3.3억 + 신생아 특례대출(최대 4억) 시 최대 예산 약 7.1억")
    void newbornSpecialPolicyCapsLoanAt400M() {
        SimulateRequest req = new SimulateRequest();
        req.setCashManwon(33000);
        req.setAnnualIncomeManwon(6500);
        req.setPolicyLoanEligible(true);
        req.setLoanPolicyCode("NEWBORN_SPECIAL");
        req.setFirstTimeBuyer(true);

        BudgetSummary summary = service.calculateBudget(req, 0);

        assertThat(summary.getMaxLoanManwon()).isLessThanOrEqualTo(40000L);
        assertThat(summary.getMaxPurchaseBudgetManwon()).isBetween(70000L, 73000L);
        assertThat(summary.getAppliedLoanRule()).contains("신생아 특례");
    }

    @Test
    @DisplayName("6·27 대책 반영: 신혼부부 디딤돌 대출 한도는 최대 3.2억, 주택가액 상한 6억 이하")
    void newlywedDidimdolCapsLoanAt320MAndHouseAt600M() {
        SimulateRequest req = new SimulateRequest();
        req.setCashManwon(35000);
        req.setAnnualIncomeManwon(7000);
        req.setPolicyLoanEligible(true);
        req.setLoanPolicyCode("NEWLYWED_DIDIMDOL");

        BudgetSummary summary = service.calculateBudget(req, 0);

        assertThat(summary.getMaxLoanManwon()).isLessThanOrEqualTo(32000L);
        assertThat(summary.getMaxPurchaseBudgetManwon()).isLessThanOrEqualTo(60000L);
    }

    @Test
    @DisplayName("N년 후 저축 복리 시뮬레이션: 3년 뒤 예산이 현재보다 커야 한다")
    void futureSavingsIncreaseBudget() {
        SimulateRequest req = new SimulateRequest();
        req.setCashManwon(12000);
        req.setAnnualIncomeManwon(6500);
        req.setMonthlySavingManwon(200);
        req.setLoanPolicyCode("STANDARD_MORTGAGE");

        BudgetSummary now = service.calculateBudget(req, 0);
        BudgetSummary later = service.calculateBudget(req, 3);

        assertThat(later.getProjectedCashManwon()).isGreaterThan(now.getProjectedCashManwon());
        assertThat(later.getMaxPurchaseBudgetManwon()).isGreaterThan(now.getMaxPurchaseBudgetManwon());
    }
}
