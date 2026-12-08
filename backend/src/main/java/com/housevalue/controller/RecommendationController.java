package com.housevalue.controller;

import com.housevalue.dto.SimulateRequest;
import com.housevalue.dto.SimulateResponse;
import com.housevalue.service.ChatParseService;
import com.housevalue.service.RecommendationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;
    private final ChatParseService chatParseService;

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "service", "housevalue");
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
}
