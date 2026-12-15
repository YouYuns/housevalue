package com.housevalue.controller;

import com.housevalue.dto.SimulateRequest;
import com.housevalue.dto.SimulateResponse;
import com.housevalue.service.ActivityLogService;
import com.housevalue.service.AiBriefingService;
import com.housevalue.service.BudgetSimulatorService;
import com.housevalue.service.ChatParseService;
import com.housevalue.service.KakaoInfraService;
import com.housevalue.service.RecommendationService;
import com.housevalue.service.VWorldPriceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;
    private final BudgetSimulatorService budgetSimulatorService;
    private final ChatParseService chatParseService;
    private final VWorldPriceService vWorldPriceService;
    private final KakaoInfraService kakaoInfraService;
    private final AiBriefingService aiBriefingService;
    private final ActivityLogService activityLogService;
    private final JdbcTemplate jdbcTemplate;

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "service", "housevalue");
    }

    @GetMapping("/policies")
    public List<?> listPolicies() {
        return budgetSimulatorService.listPolicies();
    }

    /** 아파트 단지명 직접 검색 (예: GET /api/complexes/search?q=마포그랑자이) */
    @GetMapping("/complexes/search")
    public Map<String, Object> searchComplexes(@RequestParam String q, HttpServletRequest httpReq) {
        List<SimulateResponse.RankedComplexDto> results = recommendationService.searchComplexesByName(q);
        activityLogService.record(httpReq, "COMPLEX_SEARCH", "단지명 직접 검색", q, results.size());
        return Map.of("query", q, "count", results.size(), "complexes", results);
    }

    @PostMapping("/simulate")
    public SimulateResponse simulate(@Valid @RequestBody SimulateRequest request, HttpServletRequest httpReq) {
        SimulateResponse res = recommendationService.simulate(request);
        String region = (request.getRegionPrefix() == null || request.getRegionPrefix().isBlank()) ? "수도권전체" : request.getRegionPrefix();
        String summary = String.format("현금 %d만 · 연봉 %d만 · %s · %s · %s · %s%s",
                request.getCashManwon(),
                request.getAnnualIncomeManwon(),
                request.getLoanPolicyCode(),
                region,
                request.getAreaFilter(),
                request.getMode(),
                (request.getWorkplaceQuery() != null && !request.getWorkplaceQuery().isBlank()) ? " · 직장:" + request.getWorkplaceQuery() : "");
        activityLogService.record(httpReq, "SIMULATE", summary, null, res.getTopComplexes() != null ? res.getTopComplexes().size() : 0);
        return res;
    }

    public record ChatSimulateRequest(String message, SimulateRequest currentForm) {}

    public record ChatSimulateResponse(
            SimulateRequest updatedForm,
            String assistantReply,
            List<String> changedTags,
            SimulateResponse simulation
    ) {}

    @PostMapping("/chat-simulate")
    public ChatSimulateResponse chatSimulate(@RequestBody ChatSimulateRequest req, HttpServletRequest httpReq) {
        ChatParseService.ParseResult parsed = chatParseService.parseAndMerge(req.message(), req.currentForm());
        SimulateResponse simulation = recommendationService.simulate(parsed.updatedRequest());
        activityLogService.record(
                httpReq,
                "CHAT_SEARCH",
                parsed.assistantReply(),
                req.message(),
                simulation.getTopComplexes() != null ? simulation.getTopComplexes().size() : 0
        );
        return new ChatSimulateResponse(
                parsed.updatedRequest(),
                parsed.assistantReply(),
                parsed.changedTags(),
                simulation
        );
    }

    @GetMapping("/complexes/{complexId}/public-price")
    public Map<String, Object> publicPrice(
            @PathVariable Long complexId,
            @RequestParam(required = false) Integer areaType
    ) {
        return vWorldPriceService.getOfficialPriceAndTax(complexId, areaType);
    }

    @GetMapping("/complexes/{complexId}/infra")
    public Map<String, Object> nearbyInfra(
            @PathVariable Long complexId,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng
    ) {
        return kakaoInfraService.getNearbyInfra(complexId, lat, lng);
    }

    @GetMapping("/complexes/{complexId}/news-catalyst")
    public Map<String, Object> newsCatalyst(
            @PathVariable Long complexId,
            @RequestParam(required = false) String umdNm,
            @RequestParam(required = false) String aptName
    ) {
        return aiBriefingService.getLiveNewsCatalyst(complexId, umdNm, aptName);
    }

    /** 단지·평형별 최근 5년 월별 실거래가 추이 + 최근 거래 5건 조회 (차트용) */
    @GetMapping("/complexes/{complexId}/trade-history")
    public Map<String, Object> tradeHistory(
            @PathVariable Long complexId,
            @RequestParam Integer areaType
    ) {
        List<Map<String, Object>> monthly = jdbcTemplate.queryForList("""
                SELECT
                    TO_CHAR(deal_date, 'YYYY-MM') AS ym,
                    ROUND(AVG(deal_amount))::BIGINT AS avg_price,
                    MAX(deal_amount)::BIGINT AS max_price,
                    MIN(deal_amount)::BIGINT AS min_price,
                    COUNT(*)::INT AS deal_count
                FROM apt_trade_history
                WHERE complex_id = ?
                  AND area_type = ?
                  AND COALESCE(is_canceled, FALSE) = FALSE
                  AND deal_date >= CURRENT_DATE - INTERVAL '5 years'
                GROUP BY TO_CHAR(deal_date, 'YYYY-MM')
                ORDER BY ym ASC
                """, complexId, areaType);

        List<Map<String, Object>> recentDeals = jdbcTemplate.queryForList("""
                SELECT
                    TO_CHAR(deal_date, 'YYYY.MM.DD') AS deal_date,
                    deal_amount,
                    floor,
                    exclu_use_ar
                FROM apt_trade_history
                WHERE complex_id = ?
                  AND area_type = ?
                  AND COALESCE(is_canceled, FALSE) = FALSE
                ORDER BY deal_date DESC
                LIMIT 5
                """, complexId, areaType);

        return Map.of(
                "available", !monthly.isEmpty(),
                "monthly", monthly,
                "recentDeals", recentDeals
        );
    }
}
