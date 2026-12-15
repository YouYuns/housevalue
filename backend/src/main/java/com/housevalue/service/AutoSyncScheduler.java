package com.housevalue.service;

import com.housevalue.config.HouseValueProperties;
import com.housevalue.repository.AptAreaScoreRepository;
import com.housevalue.repository.AptComplexRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Component
@RequiredArgsConstructor
public class AutoSyncScheduler {

    private static final DateTimeFormatter YM_FMT = DateTimeFormatter.ofPattern("yyyyMM");

    /** 수도권 전체 핵심 40개 시군구 (서울 25개 전체 + 경기 12 + 인천 3) */
    private static final List<String> TARGET_SGG_CODES = List.of(
            // 서울특별시 25개 자치구 전체
            "11110", // 서울 종로구
            "11140", // 서울 중구
            "11170", // 서울 용산구
            "11200", // 서울 성동구
            "11215", // 서울 광진구
            "11230", // 서울 동대문구
            "11260", // 서울 중랑구
            "11290", // 서울 성북구
            "11305", // 서울 강북구
            "11320", // 서울 도봉구
            "11350", // 서울 노원구
            "11380", // 서울 은평구
            "11410", // 서울 서대문구
            "11440", // 서울 마포구
            "11470", // 서울 양천구(목동)
            "11500", // 서울 강서구(마곡)
            "11530", // 서울 구로구
            "11545", // 서울 금천구
            "11560", // 서울 영등포구
            "11590", // 서울 동작구
            "11620", // 서울 관악구
            "11650", // 서울 서초구
            "11680", // 서울 강남구
            "11710", // 서울 송파구
            "11740", // 서울 강동구
            // 경기도 핵심 19개 시군구
            "41135", // 경기 성남 분당구
            "41131", // 경기 성남 수정구(위례·산성)
            "41133", // 경기 성남 중원구(도촌·금광)
            "41290", // 경기 과천시
            "41450", // 경기 하남시
            "41210", // 경기 광명시
            "41173", // 경기 안양 동안구(평촌)
            "41465", // 경기 용인 수지구
            "41463", // 경기 용인 기흥구(보정·동백·구성)
            "41117", // 경기 수원 영통구
            "41597", // 경기 화성시 동탄구 (2026 분구 신규 코드)
            "41192", // 경기 부천시 원미구(중동·상동)
            "41570", // 경기 김포시(한강신도시·풍무)
            "41410", // 경기 군포시(산본 1기신도시)
            "41430", // 경기 의왕시(포일·내손·백운)
            "41285", // 경기 고양 일산동구
            "41287", // 경기 고양 일산서구
            "41310", // 경기 구리시
            "41360", // 경기 남양주시(다산·별내)
            // 인천광역시 핵심 4개 구
            "28185", // 인천 연수구(송도)
            "28275", // 인천 서해구(청라·가정, 2026 분구 신규 코드)
            "28290", // 인천 검단구(검단신도시, 2026 분구 신규 코드)
            "28237"  // 인천 부평구
    );

    private final PublicApiSyncService syncService;
    private final KakaoInfraService kakaoInfraService;
    private final NewsCatalystScoringService newsCatalystScoringService;
    private final HouseValueProperties props;
    private final AptComplexRepository complexRepository;
    private final AptAreaScoreRepository scoreRepository;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile LocalDateTime lastFinishedAt;
    private volatile String lastSummary = "대기 중";

    /**
     * 서버 기동 시 DB가 비어 있으면 자동으로 최근 2개월 국토부 실거래가 + 좌표 + 스코어를 적재합니다.
     */
    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        String apiKey = props.getPublicApi().getServiceKey();
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("[AutoSync] PUBLIC_API_SERVICE_KEY가 없어 초기 자동 동기화를 건너뜁니다.");
            return;
        }
        try {
            long scoreCount = scoreRepository.count();
            if (scoreCount == 0) {
                log.info("[AutoSync] apt_area_score가 비어 있어 초기 국토부 실거래가 자동 배치를 시작합니다.");
                runFullBatch(2);
            } else {
                log.info("[AutoSync] 기존 실거래가 스코어 {}건 확인됨. 누락 좌표/거리만 점검합니다.", scoreCount);
                syncService.geocodeMissingComplexes(150);
                syncService.refreshPoiDistances();
            }
        } catch (Exception e) {
            log.error("[AutoSync] 초기 점검 실패: {}", e.getMessage());
        }
    }

    /**
     * 매일 새벽 3시 (한국시간) 최근 2개월 매매·전월세 실거래가 자동 배치 동기화
     */
    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Seoul")
    public void scheduledDailySync() {
        log.info("[AutoSync] 새벽 3시 정기 실거래가 자동 배치를 시작합니다.");
        runFullBatch(2);
    }

    @Async
    public void triggerNowAsync(int monthsBack) {
        runFullBatch(monthsBack);
    }

    /**
     * 5년 전고점(peak_price_5y) 및 전고점 대비 하락률 정밀 평가를 위한 매매 실거래가 전용 백필 (최대 60개월)
     */
    @Async
    public void backfillTradesAsync(int monthsBack) {
        String apiKey = props.getPublicApi().getServiceKey();
        if (apiKey == null || apiKey.isBlank()) {
            lastSummary = "PUBLIC_API_SERVICE_KEY 미설정";
            return;
        }
        if (!running.compareAndSet(false, true)) {
            log.info("[AutoSync] 이미 배치가 실행 중이라 5년 백필을 건너뜁니다.");
            return;
        }

        int totalTrades = 0;
        int scoreRows = 0;
        try {
            YearMonth now = YearMonth.now(ZoneId.of("Asia/Seoul"));
            int months = Math.max(1, Math.min(monthsBack, 60));

            for (int m = 0; m < months; m++) {
                String ymd = now.minusMonths(m).format(YM_FMT);
                for (String sgg : TARGET_SGG_CODES) {
                    try {
                        var t = syncService.syncAptTrades(sgg, ymd);
                        totalTrades += t.inserted();
                    } catch (Exception e) {
                        log.warn("[Backfill5Y] 매매 실패 sgg={}, ymd={}: {}", sgg, ymd, e.getMessage());
                    }
                }
                if ((m + 1) % 6 == 0) {
                    syncService.geocodeMissingComplexes(300);
                    syncService.refreshPoiDistances();
                    scoreRows = syncService.recalculateScores();
                    lastSummary = String.format("5년 백필 진행 중 (%d/%d개월 · 매매 +%d건 · 스코어 %d건)", m + 1, months, totalTrades, scoreRows);
                    log.info("[Backfill5Y] {}", lastSummary);
                }
            }

            syncService.geocodeMissingComplexes(500);
            syncService.refreshPoiDistances();
            scoreRows = syncService.recalculateScores();
            lastFinishedAt = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
            lastSummary = String.format("5년(%d개월) 매매 백필 완료: 매매 +%d건, 스코어 %d건 갱신", months, totalTrades, scoreRows);
            log.info("[Backfill5Y] {}", lastSummary);
        } catch (Exception e) {
            lastSummary = "5년 백필 중 오류: " + e.getMessage();
            log.error("[Backfill5Y] 실패", e);
        } finally {
            running.set(false);
        }
    }

    public Map<String, Object> getStatus() {
        long complexCount = -1;
        long scoreCount = -1;
        boolean dbConnected = false;
        String dbError = "";
        try {
            complexCount = complexRepository.count();
            scoreCount = scoreRepository.count();
            dbConnected = true;
        } catch (Exception e) {
            Throwable root = e;
            while (root.getCause() != null) root = root.getCause();
            dbError = root.getClass().getSimpleName() + ": " + root.getMessage();
        }
        boolean publicApiConfigured = props.getPublicApi().getServiceKey() != null
                && !props.getPublicApi().getServiceKey().isBlank();
        boolean kakaoConfigured = props.getKakao().getRestApiKey() != null
                && !props.getKakao().getRestApiKey().isBlank();
        return Map.of(
                "running", running.get(),
                "dbConnected", dbConnected,
                "dbError", dbError,
                "publicApiConfigured", publicApiConfigured,
                "kakaoConfigured", kakaoConfigured,
                "complexCount", complexCount,
                "scoreCount", scoreCount,
                "lastFinishedAt", lastFinishedAt != null ? lastFinishedAt.toString() : "",
                "lastSummary", lastSummary
        );
    }

    public void runFullBatch(int monthsBack) {
        String apiKey = props.getPublicApi().getServiceKey();
        if (apiKey == null || apiKey.isBlank()) {
            lastSummary = "PUBLIC_API_SERVICE_KEY 미설정";
            return;
        }
        if (!running.compareAndSet(false, true)) {
            log.info("[AutoSync] 이미 배치가 실행 중입니다.");
            return;
        }

        int totalTrades = 0;
        int totalRents = 0;
        int totalGeocoded = 0;
        int scoreRows = 0;

        try {
            YearMonth now = YearMonth.now(ZoneId.of("Asia/Seoul"));
            int months = Math.max(1, Math.min(monthsBack, 12));

            for (int m = 0; m < months; m++) {
                String ymd = now.minusMonths(m).format(YM_FMT);
                for (String sgg : TARGET_SGG_CODES) {
                    try {
                        var t = syncService.syncAptTrades(sgg, ymd);
                        totalTrades += t.inserted();
                    } catch (Exception e) {
                        log.warn("[AutoSync] 매매 동기화 실패 sgg={}, ymd={}: {}", sgg, ymd, e.getMessage());
                    }
                    try {
                        var s = syncService.syncAptSilvTrades(sgg, ymd);
                        totalTrades += s.inserted();
                    } catch (Exception e) {
                        log.warn("[AutoSync] 분양권전매 동기화 실패 sgg={}, ymd={}: {}", sgg, ymd, e.getMessage());
                    }
                    try {
                        var r = syncService.syncAptRents(sgg, ymd);
                        totalRents += r.inserted();
                    } catch (Exception e) {
                        log.warn("[AutoSync] 전월세 동기화 실패 sgg={}, ymd={}: {}", sgg, ymd, e.getMessage());
                    }
                }
                // 2개월 수집마다 중간 좌표·거리·스코어 반영 (사용자가 기다리지 않고 실시간 증가 확인)
                if ((m + 1) % 2 == 0) {
                    var midGeo = syncService.geocodeMissingComplexes(250);
                    totalGeocoded += midGeo.inserted();
                    syncService.refreshPoiDistances();
                    scoreRows = syncService.recalculateScores();
                }
            }

            // 좌표 없는 단지 카카오 로컬 API로 일괄 지오코딩 (최대 500개씩 1회 배치)
            var geo = syncService.geocodeMissingComplexes(500);
            totalGeocoded = geo.inserted();

            // 1) 공동주택 기본/상세정보(K-APT 세대수·주차·계단식·전기차) 균등 보강 (API 버스트 제한 방지: 1회 최대 50건)
            java.util.List<String> rotatedSggs = new java.util.ArrayList<>(TARGET_SGG_CODES);
            java.util.Collections.shuffle(rotatedSggs);
            int totalMetaAdded = 0;
            for (String sgg : rotatedSggs) {
                if (totalMetaAdded >= 50) break;
                try {
                    var metaRes = syncService.syncAptMetaBySgg(sgg, 6);
                    totalMetaAdded += metaRes.inserted();
                    Thread.sleep(500);
                } catch (Exception e) {
                    log.warn("[AutoSync] K-APT 세대수·주차 보강 실패 sgg={}: {}", sgg, e.getMessage());
                }
            }

            // 2) 건축물대장 총괄표제부(용적률·건폐율 + 미수집 세대수·주차대수) 전 48개 구 증분 보강 (일 최대 ~1,200건)
            for (String sgg : rotatedSggs) {
                try {
                    syncService.syncBuildingFarBySgg(sgg, 25);
                    Thread.sleep(300);
                } catch (Exception e) {
                    log.warn("[AutoSync] 건축물대장 용적률·세대수 보강 실패 sgg={}: {}", sgg, e.getMessage());
                }
            }

            // 지하철역 & 초등학교 PostGIS 거리 갱신 + 카카오 상권·학원가 + AI 실시간 뉴스 호재 보강
            syncService.refreshPoiDistances();
            try {
                kakaoInfraService.syncMissingInfraCounts(250);
            } catch (Exception e) {
                log.warn("[AutoSync] 카카오 상권·학원가 보강 실패: {}", e.getMessage());
            }
            try {
                newsCatalystScoringService.syncDongNewsCatalysts(40);
            } catch (Exception e) {
                log.warn("[AutoSync] AI 실시간 뉴스 호재 보강 실패: {}", e.getMessage());
            }

            // 5대 스코어 재계산
            scoreRows = syncService.recalculateScores();

            lastFinishedAt = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
            lastSummary = String.format(
                    "매매 +%d건, 전월세 +%d건, 좌표 +%d건, 스코어 %d건 갱신 완료",
                    totalTrades, totalRents, totalGeocoded, scoreRows
            );
            log.info("[AutoSync] 완료: {}", lastSummary);
        } catch (Exception e) {
            lastSummary = "배치 중 오류: " + e.getMessage();
            log.error("[AutoSync] 배치 실패", e);
        } finally {
            running.set(false);
        }
    }
}
