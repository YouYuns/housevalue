package com.housevalue.service;

import com.housevalue.dto.SimulateRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatParseService {

    private final AiBriefingService aiBriefingService;
    private final ObjectMapper objectMapper;

    public record ParseResult(SimulateRequest updatedRequest, String assistantReply, List<String> changedTags) {}

    public ParseResult parseAndMerge(String message, SimulateRequest base) {
        SimulateRequest req = copy(base != null ? base : new SimulateRequest());
        String msg = message == null ? "" : message.trim();

        // 1. Gemini LLM 자연어 파싱 우선 시도 (복잡한 문장·맥락 이해)
        ParseResult llmResult = tryParseWithGemini(msg, req);
        if (llmResult != null) {
            return llmResult;
        }

        // 2. 폴백: 규칙 기반 빠른 파싱
        List<String> changes = new ArrayList<>();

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

        // 4. N년 후 파싱 (명시적으로 "N년 뒤/후"를 말하지 않으면 현재(0년) 기준으로 리셋)
        Matcher ym = Pattern.compile("(\\d{1,2})\\s*년\\s*(?:뒤|후)").matcher(msg);
        if (ym.find()) {
            int y = Math.min(10, Math.max(0, Integer.parseInt(ym.group(1))));
            req.setYearsLater(y);
            changes.add(y + "년 후");
        } else {
            req.setYearsLater(0);
            if (msg.contains("지금") || msg.contains("당장") || msg.contains("현재")) {
                changes.add("현재 기준");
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

        // 6. 평형 파싱 (20평=49㎡, 24평=59㎡ 세분화 지원)
        if (msg.contains("10평") || msg.contains("39㎡") || msg.contains("45㎡")) {
            req.setAreaFilter("39");
            changes.add("평형: 10평대(~44㎡)");
        } else if (msg.contains("20평대")) {
            req.setAreaFilter("20s");
            changes.add("평형: 20평대(49~59㎡)");
        } else if (msg.contains("20평") || msg.contains("21평") || msg.contains("22평") || msg.contains("49")) {
            req.setAreaFilter("49");
            changes.add("평형: 20평(49㎡)");
        } else if (msg.contains("24평") || msg.contains("25평") || msg.contains("59")) {
            req.setAreaFilter("59");
            changes.add("평형: 24평(59㎡)");
        } else if (msg.contains("30평") || msg.contains("33평") || msg.contains("34평") || msg.contains("84") || msg.contains("국평")) {
            req.setAreaFilter("84");
            changes.add("평형: 30평대(74~84㎡)");
        } else if (msg.contains("40평") || msg.contains("대형")) {
            req.setAreaFilter("101+");
            changes.add("평형: 40평대+");
        } else if (msg.contains("모든 평형") || msg.contains("평형 상관")) {
            req.setAreaFilter("ALL");
            changes.add("평형: 전체");
        }

        // 7. 성향(실거주 / 투자·가치 / 아이·학군 / 출퇴근) & 세부 조건 파싱
        if (msg.contains("아이") || msg.contains("아기") || msg.contains("자녀") || msg.contains("육아")
                || msg.contains("학군") || msg.contains("초품아") || msg.contains("학교") || msg.contains("학원")) {
            req.setMode("FAMILY_EDU");
            changes.add("모드: 아이·육아/학군 우선");
            if (msg.contains("초품아")) {
                req.setElemOnly(true);
                changes.add("초품아 필수");
            }
        } else if (msg.contains("출퇴근") || msg.contains("출근") || msg.contains("직장") || msg.contains("초역세권")) {
            req.setMode("COMMUTE");
            changes.add("모드: 출퇴근·역세권 우선");
        } else if (msg.contains("갈아타") || msg.contains("징검다리") || msg.contains("환금성") || msg.contains("잘 팔리")) {
            req.setMode("STEP_UP");
            changes.add("모드: 갈아타기·환금성 우선");
        } else if (msg.contains("투자") || msg.contains("가치") || msg.contains("오를")
                || msg.contains("상승") || msg.contains("재건축") || msg.contains("저평가")) {
            req.setMode("INVESTMENT");
            changes.add("모드: 미래가치·재건축 우선");
        } else if (msg.contains("실거주") || msg.contains("살기 좋은")) {
            req.setMode("RESIDENCE");
            changes.add("모드: 실거주 균형");
        }

        if (msg.contains("대단지")) {
            req.setMinHouseholds(Math.max(req.getMinHouseholds(), 500));
            changes.add("500세대+ 대단지");
        }
        if (msg.contains("신축") || msg.contains("준신축")) {
            req.setMaxBuildAge(10);
            changes.add("10년 이내 신축");
        }

        // 8. 직장 위치 파싱 (예: "직장 마곡", "강남 출근", "여의도 출퇴근", "가산디지털단지", "판교 출근")
        String[] knownWorkplaces = {"마곡", "강남", "여의도", "광화문", "판교", "가산", "구로디지털", "성수", "잠실", "상암", "종로", "시청"};
        if (msg.contains("직장") || msg.contains("출퇴근") || msg.contains("출근") || msg.contains("회사")) {
            for (String wp : knownWorkplaces) {
                if (msg.contains(wp)) {
                    req.setWorkplaceQuery(wp);
                    changes.add("직장: " + wp);
                    break;
                }
            }
        }

        if (msg.contains("생애최초") || msg.contains("첫 집") || msg.contains("첫집")) {
            req.setFirstTimeBuyer(true);
            changes.add("생애최초 적용");
        } else if (msg.contains("유주택") || msg.contains("1주택")) {
            req.setFirstTimeBuyer(false);
            changes.add("일반 LTV 70%");
        }

        if (msg.contains("신생아")) {
            req.setPolicyLoanEligible(true);
            req.setLoanPolicyCode("NEWBORN_SPECIAL");
            changes.add("신생아 특례대출");
        } else if (msg.contains("신혼")) {
            req.setPolicyLoanEligible(true);
            req.setLoanPolicyCode("NEWLYWED_DIDIMDOL");
            changes.add("신혼부부 디딤돌");
        } else if (msg.contains("보금자리")) {
            req.setPolicyLoanEligible(true);
            req.setLoanPolicyCode("BOGEUMJARI");
            changes.add("보금자리론");
        } else if (msg.contains("디딤돌") || msg.contains("정책대출")) {
            req.setPolicyLoanEligible(true);
            req.setLoanPolicyCode("FIRST_HOME_DIDIMDOL");
            changes.add("생애최초 디딤돌");
        } else if (msg.contains("일반 주담대") || msg.contains("시중은행")) {
            req.setPolicyLoanEligible(false);
            req.setLoanPolicyCode("STANDARD_MORTGAGE");
            changes.add("시중은행 주담대");
        }

        String reply = changes.isEmpty()
                ? "입력하신 조건으로 지도를 업데이트했습니다. 예: \"현금 1억, 연봉 6천, 월 150 저축, 3년 뒤 서울 20평대\""
                : String.join(" · ", changes) + " 조건을 반영해 저장하고 TOP 단지를 다시 계산했습니다!";

        return new ParseResult(req, reply, changes);
    }

    private ParseResult tryParseWithGemini(String msg, SimulateRequest current) {
        if (msg.isBlank()) return null;
        try {
            String prompt = String.format(
                    "너는 한국 아파트 매수 조건 파서다. 사용자의 자연어 입력을 분석해 아래 JSON 스키마로만 응답해라.\n" +
                    "규칙:\n" +
                    "- 언급하지 않은 금액/소득/저축은 현재값 유지.\n" +
                    "- 'N년 뒤/후'를 명시하지 않으면 yearsLater는 반드시 0(현재 기준).\n" +
                    "- regionPrefix: 서울='11', 경기='41', 인천='28', 수도권 전체=''.\n" +
                    "- areaFilter: 10평대='39', 20평(49㎡)='49', 24~25평(59㎡)='59', 20평대 전체='20s', 30평대(74~84㎡)='84', 40평대+='101+', 전체='ALL'.\n" +
                    "- mode: 쾌적한 실거주='RESIDENCE', 갈아타기/징검다리/환금성='STEP_UP', 투자/가치/미래상승/재건축='INVESTMENT', 아이/육아/자녀/학군/초품아='FAMILY_EDU', 출퇴근/역세권 최우선='COMMUTE'.\n" +
                    "- elemOnly: 초품아를 명시적으로 원하면 true, 아니면 현재값 유지.\n" +
                    "- minHouseholds: 대단지를 원하면 500 또는 1000, 아니면 현재값 유지.\n" +
                    "- workplaceQuery: 사용자가 직장/회사/출근 위치(예: 마곡, 강남, 여의도, 가산, 판교, 성수, 광화문, 잠실, 상암 등)를 언급하면 해당 지역명 반환, 미언급시 현재값 유지.\n" +
                    "- loanPolicyCode: 신생아특례='NEWBORN_SPECIAL', 신혼부부디딤돌='NEWLYWED_DIDIMDOL', 생애최초디딤돌='FIRST_HOME_DIDIMDOL', 보금자리론='BOGEUMJARI', 시중주담대='STANDARD_MORTGAGE', 미언급시 현재값 유지.\n" +
                    "- changedTags: 이번 질문에서 해석해 반영한 핵심 조건들을 짧은 태그 배열(최대 6개)로 반환.\n" +
                    "- assistantReply: 사용자의 질문 의도(예산·정책·직장 위치·라이프스타일 등)를 어떻게 해석해 어떤 가중치로 평가했는지 친절하고 구체적인 한국어 1~2문장으로 설명.\n" +
                    "현재값: cashManwon=%d, annualIncomeManwon=%d, monthlySavingManwon=%d, regionPrefix='%s', areaFilter='%s', firstTimeBuyer=%s, policyLoanEligible=%s, loanPolicyCode='%s', mode='%s', workplaceQuery='%s'\n" +
                    "사용자 입력: \"%s\"\n" +
                    "반환 JSON 키: cashManwon(int), annualIncomeManwon(int), monthlySavingManwon(int), yearsLater(int), regionPrefix(string), areaFilter(string), firstTimeBuyer(bool), policyLoanEligible(bool), loanPolicyCode(string), mode(string), elemOnly(bool), minHouseholds(int), workplaceQuery(string), changedTags(string array), assistantReply(string)",
                    current.getCashManwon(), current.getAnnualIncomeManwon(), current.getMonthlySavingManwon(),
                    current.getRegionPrefix(), current.getAreaFilter(), current.isFirstTimeBuyer(),
                    current.isPolicyLoanEligible(), current.getLoanPolicyCode(), current.getMode(),
                    current.getWorkplaceQuery() != null ? current.getWorkplaceQuery() : "",
                    msg.replace("\"", "'")
            );

            String raw = aiBriefingService.callGeminiText(prompt, true);
            if (raw == null || raw.isBlank()) return null;

            Map<String, Object> parsed = objectMapper.readValue(raw, new TypeReference<>() {});
            SimulateRequest next = copy(current);

            if (parsed.get("cashManwon") instanceof Number n && n.longValue() > 0) next.setCashManwon(n.longValue());
            if (parsed.get("annualIncomeManwon") instanceof Number n && n.longValue() > 0) next.setAnnualIncomeManwon(n.longValue());
            if (parsed.get("monthlySavingManwon") instanceof Number n && n.longValue() >= 0) next.setMonthlySavingManwon(n.longValue());
            if (parsed.get("yearsLater") instanceof Number n) next.setYearsLater(Math.max(0, Math.min(10, n.intValue())));
            if (parsed.get("regionPrefix") instanceof String s) next.setRegionPrefix(s);
            if (parsed.get("areaFilter") instanceof String s) next.setAreaFilter(s);
            if (parsed.get("firstTimeBuyer") instanceof Boolean b) next.setFirstTimeBuyer(b);
            if (parsed.get("policyLoanEligible") instanceof Boolean b) next.setPolicyLoanEligible(b);
            if (parsed.get("loanPolicyCode") instanceof String s && !s.isBlank()) {
                next.setLoanPolicyCode(s);
                next.setPolicyLoanEligible(!"STANDARD_MORTGAGE".equalsIgnoreCase(s));
            }
            if (parsed.get("mode") instanceof String s) {
                String m = s.toUpperCase();
                if ("INVESTMENT".equals(m) || "RESIDENCE".equals(m) || "STEP_UP".equals(m) || "FAMILY_EDU".equals(m) || "COMMUTE".equals(m)) {
                    next.setMode(m);
                }
            }
            if (parsed.get("elemOnly") instanceof Boolean b) next.setElemOnly(b);
            if (parsed.get("minHouseholds") instanceof Number n && n.intValue() >= 0) next.setMinHouseholds(n.intValue());
            if (parsed.get("workplaceQuery") instanceof String s) next.setWorkplaceQuery(s.trim());

            List<String> tags = new ArrayList<>();
            if (parsed.get("changedTags") instanceof List<?> list) {
                for (Object item : list) {
                    String t = String.valueOf(item).trim();
                    if (!t.isBlank() && tags.size() < 6) tags.add(t);
                }
            }
            if (tags.isEmpty()) tags.add("AI 분석 완료");

            String reply = parsed.get("assistantReply") instanceof String s && !s.isBlank()
                    ? s.trim()
                    : "AI가 입력하신 조건을 반영해 최신 아파트 TOP 10을 다시 계산했어요!";

            return new ParseResult(next, reply, tags);
        } catch (Exception e) {
            log.warn("Gemini chat parse failed, falling back to regex: {}", e.getMessage());
            return null;
        }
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
        dst.setLoanPolicyCode(src.getLoanPolicyCode());
        dst.setMode(src.getMode());
        dst.setAreaFilter(src.getAreaFilter());
        dst.setRegionPrefix(src.getRegionPrefix());
        dst.setMinHouseholds(src.getMinHouseholds());
        dst.setMaxSubwayDistM(src.getMaxSubwayDistM());
        dst.setMinParking(src.getMinParking());
        dst.setMaxBuildAge(src.getMaxBuildAge());
        dst.setElemOnly(src.isElemOnly());
        dst.setWorkplaceQuery(src.getWorkplaceQuery());
        dst.setWorkplaceLat(src.getWorkplaceLat());
        dst.setWorkplaceLng(src.getWorkplaceLng());
        return dst;
    }
}
