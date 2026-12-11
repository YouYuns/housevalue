package com.housevalue.controller;

import com.housevalue.service.AutoSyncScheduler;
import com.housevalue.service.KakaoInfraService;
import com.housevalue.service.NewsCatalystScoringService;
import com.housevalue.service.PolicyRefreshService;
import com.housevalue.service.PublicApiSyncService;
import com.housevalue.service.PublicApiSyncService.SyncResult;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/sync")
@RequiredArgsConstructor
public class AdminSyncController {

    private final PublicApiSyncService syncService;
    private final AutoSyncScheduler autoSyncScheduler;
    private final PolicyRefreshService policyRefreshService;
    private final KakaoInfraService kakaoInfraService;
    private final NewsCatalystScoringService newsCatalystScoringService;
    private final JdbcTemplate jdbcTemplate;

    /** 예: POST /api/admin/sync/trades?sggCd=11680&dealYmd=202610 */
    @PostMapping("/trades")
    public SyncResult syncTrades(
            @RequestParam String sggCd,
            @RequestParam String dealYmd
    ) {
        return syncService.syncAptTrades(sggCd, dealYmd);
    }

    /** 예: POST /api/admin/sync/silv?sggCd=11680&dealYmd=202610 (분양권전매 실거래가) */
    @PostMapping("/silv")
    public SyncResult syncSilv(
            @RequestParam String sggCd,
            @RequestParam String dealYmd
    ) {
        return syncService.syncAptSilvTrades(sggCd, dealYmd);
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
    public SyncResult geocode(@RequestParam(defaultValue = "100") int limit) {
        SyncResult res = syncService.geocodeMissingComplexes(limit);
        syncService.refreshPoiDistances();
        return res;
    }

    /** apt_trade_history + apt_rent_history -> apt_area_score 5대 점수 재계산 */
    @PostMapping("/scores")
    public Map<String, Object> recalculateScores() {
        syncService.refreshPoiDistances();
        int updated = syncService.recalculateScores();
        return Map.of("updatedRows", updated, "message", "5대 스코어 재계산 완료");
    }

    /** 공동주택 기본/상세정보 API로 총 세대수·주차대수 보강 */
    @PostMapping("/meta")
    public SyncResult syncMeta(
            @RequestParam String sggCd,
            @RequestParam(defaultValue = "40") int limit,
            @RequestParam(defaultValue = "false") boolean skipScore
    ) {
        SyncResult res = syncService.syncAptMetaBySgg(sggCd, limit);
        if (!skipScore) {
            syncService.recalculateScores();
        }
        return res;
    }

    /** 카카오 로컬 상권·학원가(대형마트·병원·학원) DB 일괄 동기화 + 스코어 재계산 */
    @PostMapping("/infra")
    public Map<String, Object> syncInfra(
            @RequestParam(defaultValue = "100") int limit,
            @RequestParam(defaultValue = "false") boolean skipScore
    ) {
        Map<String, Object> res = kakaoInfraService.syncMissingInfraCounts(limit);
        if (!skipScore) {
            syncService.recalculateScores();
        }
        return res;
    }

    /** 네이버 실시간 뉴스 + Gemini AI로 법정동별 대형 개발 호재 자동 점수화 + 스코어 재계산 */
    @PostMapping("/news-catalysts")
    public Map<String, Object> syncNewsCatalysts(
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(defaultValue = "false") boolean skipScore
    ) {
        Map<String, Object> res = newsCatalystScoringService.syncDongNewsCatalysts(limit);
        if (!skipScore) {
            syncService.recalculateScores();
        }
        return res;
    }

    /** 건축물대장 총괄표제부 API로 용적률·건폐율·세대수 보강 */
    @PostMapping("/building")
    public SyncResult syncBuilding(
            @RequestParam String sggCd,
            @RequestParam(defaultValue = "30") int limit,
            @RequestParam(defaultValue = "false") boolean skipScore
    ) {
        SyncResult res = syncService.syncBuildingFarBySgg(sggCd, limit);
        if (!skipScore) {
            syncService.recalculateScores();
        }
        return res;
    }

    /** 수도권 핵심 15개 구 자동 배치 동기화 즉시 실행 (비동기) */
    @PostMapping("/auto-now")
    public Map<String, Object> triggerAutoSync(@RequestParam(defaultValue = "2") int months) {
        autoSyncScheduler.triggerNowAsync(months);
        return Map.of("started", true, "message", "수도권 핵심 15개 구 최근 " + months + "개월 실거래가 자동 동기화를 시작했습니다.");
    }

    /** 5년 전고점 정밀 비교용 매매 실거래가 전용 백필 (최대 60개월, 비동기) */
    @PostMapping("/backfill-trades")
    public Map<String, Object> backfillTrades(@RequestParam(defaultValue = "60") int months) {
        autoSyncScheduler.backfillTradesAsync(months);
        return Map.of("started", true, "message", "수도권 핵심 15개 구 최근 " + months + "개월(5년) 매매 실거래가 백필을 시작했습니다.");
    }

    /** 전체 DB 데이터 완성도·지역 커버리지·시장 시세 vs 점수 상관계수 자동 품질 검증 리포트 */
    @GetMapping("/quality-report")
    public Map<String, Object> qualityReport() {
        Map<String, Object> coverage = jdbcTemplate.queryForMap("""
                SELECT
                    COUNT(*) AS total_complexes,
                    COUNT(DISTINCT sgg_cd) AS covered_sgg_count,
                    ROUND(100.0 * COUNT(*) FILTER (WHERE location IS NOT NULL) / NULLIF(COUNT(*), 0), 1) AS location_pct,
                    ROUND(100.0 * COUNT(*) FILTER (WHERE total_households IS NOT NULL) / NULLIF(COUNT(*), 0), 1) AS households_pct,
                    ROUND(100.0 * COUNT(*) FILTER (WHERE far IS NOT NULL) / NULLIF(COUNT(*), 0), 1) AS far_pct,
                    ROUND(100.0 * COUNT(*) FILTER (WHERE academy_count_1km IS NOT NULL) / NULLIF(COUNT(*), 0), 1) AS kakao_infra_pct,
                    ROUND(100.0 * COUNT(*) FILTER (WHERE ai_catalyst_score IS NOT NULL) / NULLIF(COUNT(*), 0), 1) AS ai_news_pct
                FROM apt_complex
                """);
        Map<String, Object> corr = jdbcTemplate.queryForMap("""
                SELECT
                    COUNT(*) AS total_scores,
                    ROUND(CAST(CORR(
                        (s.recent_avg_price::DOUBLE PRECISION / NULLIF(s.area_type, 0)),
                        (COALESCE(s.score_location, 0) + COALESCE(s.score_product, 0))::DOUBLE PRECISION
                    ) AS NUMERIC), 3) AS market_price_score_corr
                FROM apt_area_score s
                JOIN apt_complex c ON c.id = s.complex_id
                WHERE c.total_households IS NOT NULL
                """);
        java.util.List<Map<String, Object>> byDistrict = jdbcTemplate.queryForList("""
                SELECT
                    sgg_cd,
                    COUNT(*) AS complexes,
                    ROUND(100.0 * COUNT(*) FILTER (WHERE total_households IS NOT NULL) / NULLIF(COUNT(*), 0), 1) AS households_pct,
                    ROUND(100.0 * COUNT(*) FILTER (WHERE far IS NOT NULL) / NULLIF(COUNT(*), 0), 1) AS far_pct,
                    ROUND(100.0 * COUNT(*) FILTER (WHERE academy_count_1km IS NOT NULL) / NULLIF(COUNT(*), 0), 1) AS kakao_infra_pct,
                    ROUND(100.0 * COUNT(*) FILTER (WHERE ai_catalyst_score IS NOT NULL) / NULLIF(COUNT(*), 0), 1) AS ai_news_pct
                FROM apt_complex
                GROUP BY sgg_cd
                ORDER BY sgg_cd
                """);
        return Map.of("coverage", coverage, "accuracy", corr, "byDistrict", byDistrict);
    }

    /** 현재 DB 적재 현황 및 배치 상태 조회 */
    @GetMapping("/status")
    public Map<String, Object> syncStatus() {
        return autoSyncScheduler.getStatus();
    }

    /** Gemini 실시간 웹 검색으로 최신 주택금융 대출 정책(금리·한도·상한) 즉시 갱신 */
    @PostMapping("/policies/refresh")
    public Map<String, Object> refreshPolicies() {
        return policyRefreshService.refreshPoliciesWithAiSearch();
    }
}
