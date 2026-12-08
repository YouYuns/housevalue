package com.housevalue.controller;

import com.housevalue.service.PublicApiSyncService;
import com.housevalue.service.PublicApiSyncService.SyncResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/sync")
@RequiredArgsConstructor
public class AdminSyncController {

    private final PublicApiSyncService syncService;

    /** 예: POST /api/admin/sync/trades?sggCd=11680&dealYmd=202610 */
    @PostMapping("/trades")
    public SyncResult syncTrades(
            @RequestParam String sggCd,
            @RequestParam String dealYmd
    ) {
        return syncService.syncAptTrades(sggCd, dealYmd);
    }

    /** 예: POST /api/admin/sync/rents?sggCd=11680&dealYmd=202610 */
    @PostMapping("/rents")
    public SyncResult syncRents(
            @RequestParam String sggCd,
            @RequestParam String dealYmd
    ) {
        return syncService.syncAptRents(sggCd, dealYmd);
    }

    /** 카카오 로컬 API로 좌표 없는 단지 PostGIS 좌표 일괄 업데이트 */
    @PostMapping("/geocode")
    public SyncResult geocode(@RequestParam(defaultValue = "50") int limit) {
        return syncService.geocodeMissingComplexes(limit);
    }

    /** apt_trade_history + apt_rent_history -> apt_area_score 5대 점수 재계산 */
    @PostMapping("/scores")
    public Map<String, Object> recalculateScores() {
        int updated = syncService.recalculateScores();
        return Map.of("updatedRows", updated, "message", "5대 스코어 재계산 완료");
    }
}
