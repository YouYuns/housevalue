package com.housevalue.controller;

import com.housevalue.dto.SimulateRequest;
import com.housevalue.dto.SimulateResponse;
import com.housevalue.service.AiBriefingService;
import com.housevalue.service.BudgetSimulatorService;
import com.housevalue.service.ChatParseService;
import com.housevalue.service.KakaoInfraService;
import com.housevalue.service.RecommendationService;
import com.housevalue.service.VWorldPriceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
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

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "service", "housevalue");
    }

    @GetMapping("/policies")
    public List<?> listPolicies() {
        return budgetSimulatorService.listPolicies();
    }

    @PostMapping("/simulate")
    public SimulateResponse simulate(@Valid @RequestBody SimulateRequest request) {
        return recommendationService.simulate(request);
    }

    public record ChatSimulateRequest(String message, SimulateRequest currentForm) {}

    public record ChatSimulateResponse(
            SimulateRequest updatedForm,
            String assistantReply,
            List<String> changedTags,
            SimulateResponse simulation
    ) {}

    @PostMapping("/chat-simulate")
    public ChatSimulateResponse chatSimulate(@RequestBody ChatSimulateRequest req) {
        ChatParseService.ParseResult parsed = chatParseService.parseAndMerge(req.message(), req.currentForm());
        SimulateResponse simulation = recommendationService.simulate(parsed.updatedRequest());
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

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleError(Exception e) {
        Throwable root = e;
        while (root.getCause() != null) root = root.getCause();
        log.error("API error: {}", root.getMessage(), e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                "error", e.getMessage() != null ? e.getMessage() : "Internal Server Error",
                "rootCause", root.getClass().getSimpleName() + ": " + root.getMessage()
        ));
    }
}
