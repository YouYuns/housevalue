package com.housevalue.service;

import com.housevalue.dto.SimulateRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ChatParseService {

    public record ParseResult(SimulateRequest updatedRequest, String assistantReply, List<String> changedTags) {}

    public ParseResult parseAndMerge(String message, SimulateRequest base) {
        SimulateRequest req = copy(base != null ? base : new SimulateRequest());
        List<String> changes = new ArrayList<>();
        String msg = message == null ? "" : message.trim();

        // 1. 보유 현금 파싱 (예: "현금 1억 2천", "현금 8000", "시드 1.5억", "5천만원")
        Long cash = extractKoreanMoney(msg, "(?:현금|시드|자금|모은\\s*돈|가진\\s*돈)\\s*([0-9.,]+\\s*억(?:\\s*[0-9.,]+\\s*천)?|[0-9.,]+\\s*천(?:\\s*만)?|[0-9.,]+\\s*만?)");
        if (cash != null && cash > 0) {
            req.setCashManwon(cash);
            changes.add("현금 " + formatMoney(cash));
        }

        // 2. 연봉 파싱 (예: "연봉 6천", "연봉 7500", "부부합산 1억 2천")
        Long income = extractKoreanMoney(msg, "(?:연봉|소득|부부\\s*합산|합산)\\s*([0-9.,]+\\s*억(?:\\s*[0-9.,]+\\s*천)?|[0-9.,]+\\s*천(?:\\s*만)?|[0-9.,]+\\s*만?)");
        if (income != null && income > 0) {
            req.setAnnualIncomeManwon(income);
            changes.add("연봉 " + formatMoney(income));
        }

        // 3. 월 저축액 파싱 (예: "월 150", "매달 200만원 저축", "저축 120")
        Long saving = extractKoreanMoney(msg, "(?:월|매달|매월|저축)\\s*([0-9.,]+\\s*만?)(?:\\s*원)?(?:\\s*저축)?");
        if (saving != null && saving > 0 && saving <= 2000 && (msg.contains("저축") || msg.contains("모으") || msg.contains("매달") || msg.contains("월 "))) {
            req.setMonthlySavingManwon(saving);
            changes.add("월 저축 " + saving + "만");
        }

        // 4. N년 후 파싱 (예: "3년 뒤", "5년 후", "지금 당장")
        if (msg.contains("지금") || msg.contains("당장") || msg.contains("현재")) {
            req.setYearsLater(0);
            changes.add("시점: 지금");
        } else {
            Matcher ym = Pattern.compile("(\\d{1,2})\\s*년\\s*(?:뒤|후)").matcher(msg);
            if (ym.find()) {
                int y = Math.min(10, Math.max(0, Integer.parseInt(ym.group(1))));
                req.setYearsLater(y);
                changes.add(y + "년 후");
            }
        }

        // 5. 지역 파싱
        if (msg.contains("서울")) {
            req.setRegionPrefix("11");
            changes.add("지역: 서울");
        } else if (msg.contains("경기") || msg.contains("분당") || msg.contains("수원") || msg.contains("용인") || msg.contains("동탄")) {
            req.setRegionPrefix("41");
            changes.add("지역: 경기");
        } else if (msg.contains("인천") || msg.contains("송도")) {
            req.setRegionPrefix("28");
            changes.add("지역: 인천");
        } else if (msg.contains("전체") || msg.contains("수도권")) {
            req.setRegionPrefix("");
            changes.add("지역: 전체");
        }

        // 6. 평형 파싱
        if (msg.contains("20평") || msg.contains("59")) {
            req.setAreaFilter("59");
            changes.add("평형: 20평대");
        } else if (msg.contains("30평") || msg.contains("84") || msg.contains("국평")) {
            req.setAreaFilter("84");
            changes.add("평형: 30평대");
        } else if (msg.contains("40평") || msg.contains("대형")) {
            req.setAreaFilter("101+");
            changes.add("평형: 40평+");
        } else if (msg.contains("모든 평형") || msg.contains("평형 상관")) {
            req.setAreaFilter("ALL");
            changes.add("평형: 전체");
        }

        // 7. 성향(실거주 vs 투자) & 자격
        if (msg.contains("투자") || msg.contains("갈아타") || msg.contains("오를") || msg.contains("상승")) {
            req.setMode("INVESTMENT");
            changes.add("모드: 가치상승 우선");
        } else if (msg.contains("실거주") || msg.contains("살기 좋은")) {
            req.setMode("RESIDENCE");
            changes.add("모드: 실거주 우선");
        }

        if (msg.contains("생애최초") || msg.contains("첫 집") || msg.contains("첫집")) {
            req.setFirstTimeBuyer(true);
            changes.add("생애최초 적용");
        } else if (msg.contains("유주택") || msg.contains("1주택")) {
            req.setFirstTimeBuyer(false);
            changes.add("일반 LTV 70%");
        }

        if (msg.contains("신생아") || msg.contains("신혼") || msg.contains("디딤돌") || msg.contains("정책대출")) {
            req.setPolicyLoanEligible(true);
            changes.add("정책대출 우대금리");
        }

        String reply = changes.isEmpty()
                ? "입력하신 조건으로 지도를 업데이트했습니다. 예: \"현금 1억, 연봉 6천, 월 150 저축, 3년 뒤 서울 20평대\""
                : String.join(" · ", changes) + " 조건을 반영해 저장하고 TOP 단지를 다시 계산했습니다!";

        return new ParseResult(req, reply, changes);
    }

    private Long extractKoreanMoney(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        if (!m.find()) return null;
        String raw = m.group(1).replace(",", "").replace(" ", "");
        try {
            if (raw.contains("억")) {
                String[] parts = raw.split("억");
                double eok = Double.parseDouble(parts[0]);
                long total = Math.round(eok * 10000);
                if (parts.length > 1 && !parts[1].isBlank()) {
                    String rem = parts[1].replace("만원", "").replace("만", "");
                    if (rem.contains("천")) {
                        double cheon = Double.parseDouble(rem.replace("천", ""));
                        total += Math.round(cheon * 1000);
                    } else if (!rem.isBlank()) {
                        total += Math.round(Double.parseDouble(rem));
                    }
                }
                return total;
            }
            if (raw.contains("천")) {
                String num = raw.replace("천만", "").replace("천", "");
                return Math.round(Double.parseDouble(num) * 1000);
            }
            String num = raw.replace("만", "");
            return Math.round(Double.parseDouble(num));
        } catch (Exception e) {
            return null;
        }
    }

    private String formatMoney(long manwon) {
        long eok = manwon / 10000;
        long rest = manwon % 10000;
        if (eok == 0) return manwon + "만";
        return rest == 0 ? eok + "억" : eok + "억 " + rest + "만";
    }

    private SimulateRequest copy(SimulateRequest src) {
        SimulateRequest dst = new SimulateRequest();
        dst.setCashManwon(src.getCashManwon());
        dst.setAnnualIncomeManwon(src.getAnnualIncomeManwon());
        dst.setExistingMonthlyDebtManwon(src.getExistingMonthlyDebtManwon());
        dst.setMonthlySavingManwon(src.getMonthlySavingManwon());
        dst.setYearsLater(src.getYearsLater());
        dst.setHousePriceGrowthRate(src.getHousePriceGrowthRate());
        dst.setSavingReturnRate(src.getSavingReturnRate());
        dst.setIncomeGrowthRate(src.getIncomeGrowthRate());
        dst.setMortgageInterestRate(src.getMortgageInterestRate());
        dst.setFirstTimeBuyer(src.isFirstTimeBuyer());
        dst.setPolicyLoanEligible(src.isPolicyLoanEligible());
        dst.setMode(src.getMode());
        dst.setAreaFilter(src.getAreaFilter());
        dst.setRegionPrefix(src.getRegionPrefix());
        return dst;
    }
}
