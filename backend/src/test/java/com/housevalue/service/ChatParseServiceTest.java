package com.housevalue.service;

import com.housevalue.dto.SimulateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class ChatParseServiceTest {

    private ChatParseService service;

    @BeforeEach
    void setUp() {
        AiBriefingService aiMock = Mockito.mock(AiBriefingService.class);
        when(aiMock.callGeminiText(anyString(), anyBoolean())).thenReturn(null);
        service = new ChatParseService(aiMock, new ObjectMapper());
    }

    @Test
    @DisplayName("현금·연봉·신생아 특례·서울 20평대 자연어 파싱 및 미언급 시 현재 기준(0년) 적용")
    void parsesKoreanBudgetAndDefaultsToCurrentYear() {
        SimulateRequest base = new SimulateRequest();
        base.setYearsLater(3);

        var res = service.parseAndMerge("현금 3억 3천, 연봉 7천, 신생아 특례, 서울 20평대", base);
        SimulateRequest updated = res.updatedRequest();

        assertThat(updated.getCashManwon()).isEqualTo(33000L);
        assertThat(updated.getAnnualIncomeManwon()).isEqualTo(7000L);
        assertThat(updated.getLoanPolicyCode()).isEqualTo("NEWBORN_SPECIAL");
        assertThat(updated.getRegionPrefix()).isEqualTo("11");
        assertThat(updated.getAreaFilter()).isEqualTo("20s");
        assertThat(updated.getYearsLater()).isEqualTo(0);
    }

    @Test
    @DisplayName("명시적으로 N년 뒤를 입력하면 yearsLater가 정확히 반영된다")
    void parsesExplicitYearsLater() {
        var res = service.parseAndMerge("3년 뒤 경기 30평대 투자", new SimulateRequest());
        SimulateRequest updated = res.updatedRequest();

        assertThat(updated.getYearsLater()).isEqualTo(3);
        assertThat(updated.getRegionPrefix()).isEqualTo("41");
        assertThat(updated.getAreaFilter()).isEqualTo("84");
        assertThat(updated.getMode()).isEqualTo("INVESTMENT");
    }
}
