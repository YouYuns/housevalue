package com.housevalue.service;

import com.housevalue.domain.LoanPolicy;
import com.housevalue.repository.LoanPolicyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class PolicyRefreshService {

    private final AiBriefingService aiBriefingService;
    private final LoanPolicyRepository policyRepository;
    private final ObjectMapper objectMapper;

    /**
     * 매주 월요일 새벽 4시(한국시간) Gemini 실시간 웹 검색으로 최신 주택금융 대출 정책 자동 점검·갱신
     */
    @Scheduled(cron = "0 0 4 * * MON", zone = "Asia/Seoul")
    public void weeklyPolicyRefresh() {
        log.info("[PolicyRefresh] 주간 최신 주택금융 정책 자동 점검 시작");
        refreshPoliciesWithAiSearch();
    }

    @Transactional
    public Map<String, Object> refreshPoliciesWithAiSearch() {
        String today = LocalDate.now().toString();
        String prompt = String.format(
                "오늘 날짜(%s) 기준 대한민국 최신 주택금융 대출 정책을 웹 검색해서 아래 5개 정책의 최신 수치를 JSON 배열로만 반환해라. 설명 텍스트나 마크다운 없이 순수 JSON 배열만 출력해라.\n" +
                "대상 code: NEWBORN_SPECIAL(신생아 특례 디딤돌), NEWLYWED_DIDIMDOL(신혼부부 디딤돌), FIRST_HOME_DIDIMDOL(생애최초 디딤돌), BOGEUMJARI(보금자리론), STANDARD_MORTGAGE(시중은행 주담대)\n" +
                "각 원소 키: code(string), annualRate(number, 대표 연금리 %%), maxLoanManwon(int, 만원 단위), maxHouseManwon(int, 주택가액 상한 만원, 상한없으면 0), summary(string, 50자 이내 핵심 요약)",
                today
        );

        try {
            String raw = aiBriefingService.callGeminiText(prompt, false, true);
            if (raw == null || raw.isBlank()) {
                return Map.of("updated", 0, "message", "Gemini 응답 없음 (GEMINI_API_KEY 확인 필요)");
            }

            // 마크다운 코드펜스 제거 후 JSON 배열 추출
            String cleaned = raw.replaceAll("(?s)```json\\s*", "").replaceAll("```", "").trim();
            int start = cleaned.indexOf('[');
            int end = cleaned.lastIndexOf(']');
            if (start < 0 || end <= start) {
                return Map.of("updated", 0, "message", "정책 JSON 파싱 실패");
            }
            cleaned = cleaned.substring(start, end + 1);

            List<Map<String, Object>> items = objectMapper.readValue(cleaned, new TypeReference<>() {});
            int updated = 0;

            for (Map<String, Object> item : items) {
                String code = item.get("code") != null ? String.valueOf(item.get("code")).trim() : "";
                LoanPolicy existing = policyRepository.findById(code).orElse(null);
                if (existing == null) continue;

                // AI 환각 방어용 합리적 범위 검증
                if (item.get("annualRate") instanceof Number r) {
                    double rate = r.doubleValue();
                    if (rate >= 1.0 && rate <= 8.0) {
                        existing.setAnnualRate(BigDecimal.valueOf(rate).setScale(2, RoundingMode.HALF_UP));
                    }
                }
                if (item.get("maxLoanManwon") instanceof Number ml) {
                    long loan = ml.longValue();
                    if (loan >= 10000L && loan <= 100000L) {
                        existing.setMaxLoanManwon(loan);
                    }
                }
                if (item.get("maxHouseManwon") instanceof Number mh) {
                    long house = mh.longValue();
                    if (house >= 0L && house <= 200000L) {
                        existing.setMaxHouseManwon(house);
                    }
                }
                if (item.get("summary") instanceof String s && !s.isBlank()) {
                    existing.setSummary(s.length() > 190 ? s.substring(0, 190) : s);
                }
                existing.setUpdatedAt(LocalDateTime.now());
                policyRepository.save(existing);
                updated++;
            }

            return Map.of("updated", updated, "message", "최신 주택금융 정책 " + updated + "건 자동 갱신 완료");
        } catch (Exception e) {
            log.warn("[PolicyRefresh] 자동 갱신 실패: {}", e.getMessage());
            return Map.of("updated", 0, "message", "정책 갱신 중 오류: " + e.getMessage());
        }
    }
}
