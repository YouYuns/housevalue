package com.housevalue.repository;

import com.housevalue.domain.AptAreaScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface AptAreaScoreRepository extends JpaRepository<AptAreaScore, Long> {

    Optional<AptAreaScore> findByComplexIdAndAreaType(Long complexId, Short areaType);

    @Modifying
    @Query(value = "UPDATE apt_area_score SET ai_summary = :summary, ai_summary_updated_at = NOW() WHERE id = :id", nativeQuery = true)
    void updateAiSummary(@Param("id") Long id, @Param("summary") String summary);

    @Modifying
    @Query(value = """
            UPDATE apt_trade_history
            SET area_type = GREATEST(10, FLOOR(exclu_use_ar))
            WHERE area_type <> GREATEST(10, FLOOR(exclu_use_ar))
            """, nativeQuery = true)
    int reclassifyTradeAreaTypes();

    @Modifying
    @Query(value = """
            UPDATE apt_rent_history
            SET area_type = GREATEST(10, FLOOR(exclu_use_ar))
            WHERE area_type <> GREATEST(10, FLOOR(exclu_use_ar))
            """, nativeQuery = true)
    int reclassifyRentAreaTypes();

    @Modifying
    @Query(value = """
            DELETE FROM apt_area_score s
            WHERE NOT EXISTS (
                SELECT 1 FROM apt_trade_history t
                WHERE t.complex_id = s.complex_id
                  AND t.area_type = s.area_type
                  AND t.is_canceled = FALSE
            )
            """, nativeQuery = true)
    int deleteStaleAreaScores();

    interface RankedComplexRow {
        Long getScoreId();
        Long getComplexId();
        String getAptName();
        String getSggCd();
        String getUmdNm();
        String getRoadAddress();
        Short getBuildYear();
        Integer getTotalHouseholds();
        BigDecimal getParkingPerHousehold();
        BigDecimal getFar();
        String getHallType();
        BigDecimal getUndergroundParkingRatio();
        Integer getEvChargerCount();
        String getNearestSubwayName();
        Integer getNearestSubwayDistM();
        Integer getNearestElemDistM();
        String getNearestCatalystName();
        Integer getNearestCatalystDistM();
        String getNearestParkName();
        Integer getNearestParkDistM();
        Integer getSubwayLineCount();
        String getAiCatalystTags();
        String getAiCatalystSummary();
        Integer getAcademyCount1km();
        String getLatestDealYm();
        Short getAreaType();
        Long getRecentAvgPrice();
        Long getPeakPrice5y();
        BigDecimal getDropRateFromPeak();
        Long getRecentJeonseAvg();
        BigDecimal getJeonseRatio();
        Integer getTradeCount6m();
        BigDecimal getScorePrice();
        BigDecimal getScoreLocation();
        BigDecimal getScoreProduct();
        BigDecimal getScoreDefense();
        BigDecimal getScoreInfra();
        BigDecimal getTotalScore();
        Long getAvmPredictedPrice();
        BigDecimal getAvmUndervaluedPct();
        String getAiSummary();
        Integer getWorkDistM();
        Double getLat();
        Double getLng();
    }

    @Query(value = """
            SELECT * FROM (
            SELECT
                ROW_NUMBER() OVER (
                    PARTITION BY c.id
                    ORDER BY ROUND(
                        LEAST(
                            100,
                            GREATEST(
                                0,
                                (COALESCE(s.score_price, 0) * CAST(:wPrice AS NUMERIC)) +
                                (COALESCE(s.score_location, 0) * CAST(:wLocation AS NUMERIC)) +
                                (COALESCE(s.score_product, 0) * CAST(:wProduct AS NUMERIC)) +
                                (COALESCE(s.score_defense, 0) * CAST(:wDefense AS NUMERIC)) +
                                (COALESCE(s.score_infra, 0) * CAST(:wInfra AS NUMERIC)) +
                                (CASE :mode
                                    WHEN 'RESIDENCE' THEN
                                        (CASE WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m <= 500 THEN 5 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 1200 THEN -11 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 900 THEN -6 ELSE 0 END) +
                                        (CASE WHEN c.build_year >= 2015 THEN 7 WHEN c.build_year >= 2010 THEN 4 WHEN c.build_year IS NOT NULL AND c.build_year < 1996 THEN -5 ELSE 0 END) +
                                        (CASE WHEN c.parking_per_household >= 1.2 THEN 4 WHEN c.parking_per_household >= 1.0 THEN 2 WHEN c.parking_per_household IS NOT NULL AND c.parking_per_household < 0.7 THEN -4 ELSE 0 END) +
                                        (CASE WHEN COALESCE(c.underground_parking_ratio, 0) >= 80 THEN 3 ELSE 0 END) +
                                        (CASE WHEN c.hall_type LIKE '%복도%' THEN -3 WHEN c.hall_type LIKE '%계단%' THEN 2 ELSE 0 END)
                                    WHEN 'STEP_UP' THEN
                                        (CASE WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m <= 500 THEN 5 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 1200 THEN -9 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 900 THEN -5 ELSE 0 END) +
                                        (CASE WHEN COALESCE(s.trade_count_6m, 0) >= 10 THEN 9 WHEN COALESCE(s.trade_count_6m, 0) >= 6 THEN 5 WHEN COALESCE(s.trade_count_6m, 0) <= 2 THEN -5 ELSE 0 END) +
                                        (CASE WHEN COALESCE(c.total_households, 0) >= 1500 THEN 6 WHEN COALESCE(c.total_households, 0) >= 1000 THEN 3 WHEN c.total_households IS NOT NULL AND c.total_households < 300 THEN -5 ELSE 0 END) +
                                        (CASE WHEN COALESCE(s.jeonse_ratio, 0) >= 60 THEN 4 ELSE 0 END) +
                                        (CASE WHEN s.area_type BETWEEN 55 AND 85 THEN 3 ELSE 0 END)
                                    WHEN 'FAMILY_EDU' THEN
                                        (CASE WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 1200 THEN -7 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 900 THEN -3 ELSE 0 END) +
                                        (CASE WHEN c.nearest_elem_dist_m IS NOT NULL AND c.nearest_elem_dist_m <= 350 THEN 8 WHEN c.nearest_elem_dist_m IS NOT NULL AND c.nearest_elem_dist_m > 700 THEN -6 ELSE 0 END) +
                                        (CASE WHEN COALESCE(c.academy_count_1km, 0) >= 30 THEN 7 WHEN COALESCE(c.academy_count_1km, 0) >= 15 THEN 4 WHEN c.academy_count_1km IS NOT NULL AND c.academy_count_1km < 5 THEN -4 ELSE 0 END) +
                                        (CASE WHEN COALESCE(c.underground_parking_ratio, 0) >= 80 THEN 4 ELSE 0 END) +
                                        (CASE WHEN COALESCE(c.total_households, 0) >= 1000 THEN 3 ELSE 0 END)
                                    WHEN 'COMMUTE' THEN
                                        (CASE WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m <= 400 THEN 10 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m <= 650 THEN 5 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 1200 THEN -14 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 900 THEN -8 ELSE 0 END) +
                                        (CASE WHEN COALESCE(sl.line_cnt, 0) >= 3 THEN 10 WHEN COALESCE(sl.line_cnt, 0) >= 2 THEN 6 ELSE 0 END)
                                    WHEN 'INVESTMENT' THEN
                                        (CASE WHEN COALESCE(s.avm_undervalued_pct, 0) >= 8 THEN 10 WHEN COALESCE(s.avm_undervalued_pct, 0) >= 3 THEN 5 WHEN COALESCE(s.avm_undervalued_pct, 0) <= -10 THEN -5 ELSE 0 END) +
                                        (CASE WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 1200 THEN -6 ELSE 0 END) +
                                        (CASE WHEN c.build_year IS NOT NULL AND c.build_year <= 1996 THEN 7 ELSE 0 END) +
                                        (CASE WHEN c.build_year IS NOT NULL AND c.build_year <= 1996 AND c.far IS NOT NULL AND c.far <= 200 THEN 4 ELSE 0 END) +
                                        (CASE WHEN cat.dist_m IS NOT NULL AND cat.dist_m <= 1500 THEN 6 ELSE 0 END) +
                                        (CASE WHEN COALESCE(c.ai_catalyst_score, 0) >= 13 THEN 6 ELSE 0 END) +
                                        (CASE WHEN COALESCE(s.drop_rate_from_peak, 0) >= 12 THEN 5 ELSE 0 END)
                                    ELSE 0
                                END) +
                                (CASE
                                    WHEN CAST(:workLat AS DOUBLE PRECISION) = 0 OR c.location IS NULL THEN 0
                                    WHEN ST_Distance(CAST(c.location AS geography), CAST(ST_SetSRID(ST_MakePoint(CAST(:workLng AS DOUBLE PRECISION), CAST(:workLat AS DOUBLE PRECISION)), 4326) AS geography)) <= 3500
                                        THEN 12 * CAST(:workWeight AS NUMERIC)
                                    WHEN ST_Distance(CAST(c.location AS geography), CAST(ST_SetSRID(ST_MakePoint(CAST(:workLng AS DOUBLE PRECISION), CAST(:workLat AS DOUBLE PRECISION)), 4326) AS geography)) <= 7000
                                        THEN 8 * CAST(:workWeight AS NUMERIC)
                                    WHEN ST_Distance(CAST(c.location AS geography), CAST(ST_SetSRID(ST_MakePoint(CAST(:workLng AS DOUBLE PRECISION), CAST(:workLat AS DOUBLE PRECISION)), 4326) AS geography)) <= 12000
                                        THEN 4 * CAST(:workWeight AS NUMERIC)
                                    WHEN ST_Distance(CAST(c.location AS geography), CAST(ST_SetSRID(ST_MakePoint(CAST(:workLng AS DOUBLE PRECISION), CAST(:workLat AS DOUBLE PRECISION)), 4326) AS geography)) <= 18000
                                        THEN 0
                                    ELSE -5 * CAST(:workWeight AS NUMERIC)
                                END)
                            )
                        ),
                        1
                    ) DESC, s.trade_count_6m DESC
                ) AS complex_rn,
                s.id AS scoreId,
                c.id AS complexId,
                c.apt_name AS aptName,
                c.sgg_cd AS sggCd,
                c.umd_nm AS umdNm,
                c.road_address AS roadAddress,
                c.build_year AS buildYear,
                c.total_households AS totalHouseholds,
                c.parking_per_household AS parkingPerHousehold,
                c.far AS far,
                c.hall_type AS hallType,
                c.underground_parking_ratio AS undergroundParkingRatio,
                c.ev_charger_count AS evChargerCount,
                c.nearest_subway_name AS nearestSubwayName,
                c.nearest_subway_dist_m AS nearestSubwayDistM,
                c.nearest_elem_dist_m AS nearestElemDistM,
                cat.name AS nearestCatalystName,
                cat.dist_m AS nearestCatalystDistM,
                pk.name AS nearestParkName,
                pk.dist_m AS nearestParkDistM,
                COALESCE(sl.line_cnt, 0) AS subwayLineCount,
                c.ai_catalyst_tags AS aiCatalystTags,
                c.ai_catalyst_summary AS aiCatalystSummary,
                c.academy_count_1km AS academyCount1km,
                ld.latest_deal_ym AS latestDealYm,
                s.area_type AS areaType,
                s.recent_avg_price AS recentAvgPrice,
                s.peak_price_5y AS peakPrice5y,
                s.drop_rate_from_peak AS dropRateFromPeak,
                s.recent_jeonse_avg AS recentJeonseAvg,
                s.jeonse_ratio AS jeonseRatio,
                s.trade_count_6m AS tradeCount6m,
                s.score_price AS scorePrice,
                s.score_location AS scoreLocation,
                s.score_product AS scoreProduct,
                s.score_defense AS scoreDefense,
                s.score_infra AS scoreInfra,
                ROUND(
                    LEAST(
                        100,
                        GREATEST(
                            0,
                            (COALESCE(s.score_price, 0) * CAST(:wPrice AS NUMERIC)) +
                            (COALESCE(s.score_location, 0) * CAST(:wLocation AS NUMERIC)) +
                            (COALESCE(s.score_product, 0) * CAST(:wProduct AS NUMERIC)) +
                            (COALESCE(s.score_defense, 0) * CAST(:wDefense AS NUMERIC)) +
                            (COALESCE(s.score_infra, 0) * CAST(:wInfra AS NUMERIC)) +
                            (CASE :mode
                                WHEN 'RESIDENCE' THEN
                                    (CASE WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m <= 500 THEN 5 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 1200 THEN -11 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 900 THEN -6 ELSE 0 END) +
                                    (CASE WHEN c.build_year >= 2015 THEN 7 WHEN c.build_year >= 2010 THEN 4 WHEN c.build_year IS NOT NULL AND c.build_year < 1996 THEN -5 ELSE 0 END) +
                                    (CASE WHEN c.parking_per_household >= 1.2 THEN 4 WHEN c.parking_per_household >= 1.0 THEN 2 WHEN c.parking_per_household IS NOT NULL AND c.parking_per_household < 0.7 THEN -4 ELSE 0 END) +
                                    (CASE WHEN COALESCE(c.underground_parking_ratio, 0) >= 80 THEN 3 ELSE 0 END) +
                                    (CASE WHEN c.hall_type LIKE '%복도%' THEN -3 WHEN c.hall_type LIKE '%계단%' THEN 2 ELSE 0 END)
                                WHEN 'STEP_UP' THEN
                                    (CASE WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m <= 500 THEN 5 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 1200 THEN -9 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 900 THEN -5 ELSE 0 END) +
                                    (CASE WHEN COALESCE(s.trade_count_6m, 0) >= 10 THEN 9 WHEN COALESCE(s.trade_count_6m, 0) >= 6 THEN 5 WHEN COALESCE(s.trade_count_6m, 0) <= 2 THEN -5 ELSE 0 END) +
                                    (CASE WHEN COALESCE(c.total_households, 0) >= 1500 THEN 6 WHEN COALESCE(c.total_households, 0) >= 1000 THEN 3 WHEN c.total_households IS NOT NULL AND c.total_households < 300 THEN -5 ELSE 0 END) +
                                    (CASE WHEN COALESCE(s.jeonse_ratio, 0) >= 60 THEN 4 ELSE 0 END) +
                                    (CASE WHEN s.area_type BETWEEN 55 AND 85 THEN 3 ELSE 0 END)
                                WHEN 'FAMILY_EDU' THEN
                                    (CASE WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 1200 THEN -7 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 900 THEN -3 ELSE 0 END) +
                                    (CASE WHEN c.nearest_elem_dist_m IS NOT NULL AND c.nearest_elem_dist_m <= 350 THEN 8 WHEN c.nearest_elem_dist_m IS NOT NULL AND c.nearest_elem_dist_m > 700 THEN -6 ELSE 0 END) +
                                    (CASE WHEN COALESCE(c.academy_count_1km, 0) >= 30 THEN 7 WHEN COALESCE(c.academy_count_1km, 0) >= 15 THEN 4 WHEN c.academy_count_1km IS NOT NULL AND c.academy_count_1km < 5 THEN -4 ELSE 0 END) +
                                    (CASE WHEN COALESCE(c.underground_parking_ratio, 0) >= 80 THEN 4 ELSE 0 END) +
                                    (CASE WHEN COALESCE(c.total_households, 0) >= 1000 THEN 3 ELSE 0 END)
                                WHEN 'COMMUTE' THEN
                                    (CASE WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m <= 400 THEN 10 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m <= 650 THEN 5 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 1200 THEN -14 WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 900 THEN -8 ELSE 0 END) +
                                    (CASE WHEN COALESCE(sl.line_cnt, 0) >= 3 THEN 10 WHEN COALESCE(sl.line_cnt, 0) >= 2 THEN 6 ELSE 0 END)
                                WHEN 'INVESTMENT' THEN
                                    (CASE WHEN COALESCE(s.avm_undervalued_pct, 0) >= 8 THEN 10 WHEN COALESCE(s.avm_undervalued_pct, 0) >= 3 THEN 5 WHEN COALESCE(s.avm_undervalued_pct, 0) <= -10 THEN -5 ELSE 0 END) +
                                    (CASE WHEN c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m > 1200 THEN -6 ELSE 0 END) +
                                    (CASE WHEN c.build_year IS NOT NULL AND c.build_year <= 1996 THEN 7 ELSE 0 END) +
                                    (CASE WHEN c.build_year IS NOT NULL AND c.build_year <= 1996 AND c.far IS NOT NULL AND c.far <= 200 THEN 4 ELSE 0 END) +
                                    (CASE WHEN cat.dist_m IS NOT NULL AND cat.dist_m <= 1500 THEN 6 ELSE 0 END) +
                                    (CASE WHEN COALESCE(c.ai_catalyst_score, 0) >= 13 THEN 6 ELSE 0 END) +
                                    (CASE WHEN COALESCE(s.drop_rate_from_peak, 0) >= 12 THEN 5 ELSE 0 END)
                                ELSE 0
                            END) +
                            (CASE
                                WHEN CAST(:workLat AS DOUBLE PRECISION) = 0 OR c.location IS NULL THEN 0
                                WHEN ST_Distance(CAST(c.location AS geography), CAST(ST_SetSRID(ST_MakePoint(CAST(:workLng AS DOUBLE PRECISION), CAST(:workLat AS DOUBLE PRECISION)), 4326) AS geography)) <= 3500
                                    THEN 12 * CAST(:workWeight AS NUMERIC)
                                WHEN ST_Distance(CAST(c.location AS geography), CAST(ST_SetSRID(ST_MakePoint(CAST(:workLng AS DOUBLE PRECISION), CAST(:workLat AS DOUBLE PRECISION)), 4326) AS geography)) <= 7000
                                    THEN 8 * CAST(:workWeight AS NUMERIC)
                                WHEN ST_Distance(CAST(c.location AS geography), CAST(ST_SetSRID(ST_MakePoint(CAST(:workLng AS DOUBLE PRECISION), CAST(:workLat AS DOUBLE PRECISION)), 4326) AS geography)) <= 12000
                                    THEN 4 * CAST(:workWeight AS NUMERIC)
                                WHEN ST_Distance(CAST(c.location AS geography), CAST(ST_SetSRID(ST_MakePoint(CAST(:workLng AS DOUBLE PRECISION), CAST(:workLat AS DOUBLE PRECISION)), 4326) AS geography)) <= 18000
                                    THEN 0
                                ELSE -5 * CAST(:workWeight AS NUMERIC)
                            END)
                        )
                    ),
                    1
                ) AS totalScore,
                s.avm_predicted_price AS avmPredictedPrice,
                s.avm_undervalued_pct AS avmUndervaluedPct,
                s.ai_summary AS aiSummary,
                CASE
                    WHEN CAST(:workLat AS DOUBLE PRECISION) <> 0 AND c.location IS NOT NULL
                    THEN CAST(ROUND(CAST(ST_Distance(CAST(c.location AS geography), CAST(ST_SetSRID(ST_MakePoint(CAST(:workLng AS DOUBLE PRECISION), CAST(:workLat AS DOUBLE PRECISION)), 4326) AS geography)) AS NUMERIC)) AS INTEGER)
                    ELSE NULL
                END AS workDistM,
                ST_Y(c.location) AS lat,
                ST_X(c.location) AS lng
            FROM apt_area_score s
            JOIN apt_complex c ON c.id = s.complex_id
            LEFT JOIN LATERAL (
                SELECT
                    p.name,
                    CAST(ROUND(CAST(ST_Distance(CAST(c.location AS geography), CAST(p.location AS geography)) AS NUMERIC)) AS INTEGER) AS dist_m
                FROM poi_place p
                WHERE p.category = 'FUTURE_RAIL'
                  AND c.location IS NOT NULL
                ORDER BY c.location <-> p.location
                LIMIT 1
            ) cat ON TRUE
            LEFT JOIN LATERAL (
                SELECT
                    p.name,
                    CAST(ROUND(CAST(ST_Distance(CAST(c.location AS geography), CAST(p.location AS geography)) AS NUMERIC)) AS INTEGER) AS dist_m
                FROM poi_place p
                WHERE p.category = 'PARK'
                  AND c.location IS NOT NULL
                ORDER BY c.location <-> p.location
                LIMIT 1
            ) pk ON TRUE
            LEFT JOIN LATERAL (
                SELECT CAST(COUNT(DISTINCT p.sub_info) AS INTEGER) AS line_cnt
                FROM poi_place p
                WHERE p.category = 'SUBWAY'
                  AND c.location IS NOT NULL
                  AND ST_DWithin(CAST(c.location AS geography), CAST(p.location AS geography), 800)
            ) sl ON TRUE
            LEFT JOIN LATERAL (
                SELECT TO_CHAR(MAX(t.deal_date), 'YY.MM') AS latest_deal_ym
                FROM apt_trade_history t
                WHERE t.complex_id = c.id
                  AND t.area_type = s.area_type
                  AND COALESCE(t.is_canceled, FALSE) = FALSE
            ) ld ON TRUE
            WHERE s.recent_avg_price BETWEEN :minPrice AND :maxPrice
              AND s.area_type BETWEEN :areaMin AND :areaMax
              AND c.sgg_cd LIKE :sggPrefix
              AND (:minHouseholds = 0 OR COALESCE(c.total_households, 0) >= :minHouseholds)
              AND (:maxSubwayDistM = 0 OR (c.nearest_subway_dist_m IS NOT NULL AND c.nearest_subway_dist_m <= :maxSubwayDistM))
              AND (:minParking = 0 OR COALESCE(c.parking_per_household, 0) >= CAST(:minParking AS NUMERIC))
              AND (:minBuildYear = 0 OR (c.build_year IS NOT NULL AND c.build_year >= :minBuildYear))
              AND (:elemOnly = FALSE OR (c.nearest_elem_dist_m IS NOT NULL AND c.nearest_elem_dist_m <= 400))
            ) ranked
            WHERE ranked.complex_rn = 1
            ORDER BY ranked.totalScore DESC, ranked.tradeCount6m DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<RankedComplexRow> findRankedTopComplexes(
            @Param("minPrice") long minPrice,
            @Param("maxPrice") long maxPrice,
            @Param("areaMin") int areaMin,
            @Param("areaMax") int areaMax,
            @Param("sggPrefix") String sggPrefix,
            @Param("minHouseholds") int minHouseholds,
            @Param("maxSubwayDistM") int maxSubwayDistM,
            @Param("minParking") double minParking,
            @Param("minBuildYear") int minBuildYear,
            @Param("elemOnly") boolean elemOnly,
            @Param("wPrice") double wPrice,
            @Param("wLocation") double wLocation,
            @Param("wProduct") double wProduct,
            @Param("wDefense") double wDefense,
            @Param("wInfra") double wInfra,
            @Param("mode") String mode,
            @Param("workLat") double workLat,
            @Param("workLng") double workLng,
            @Param("workWeight") double workWeight,
            @Param("limit") int limit
    );

    /**
     * 아파트 단지명 또는 법정동 키워드로 직접 검색 (평형별 전체 스코어 + AI 적정가 반환)
     */
    @Query(value = """
            SELECT
                s.id AS scoreId,
                c.id AS complexId,
                c.apt_name AS aptName,
                c.sgg_cd AS sggCd,
                c.umd_nm AS umdNm,
                c.road_address AS roadAddress,
                c.build_year AS buildYear,
                c.total_households AS totalHouseholds,
                c.parking_per_household AS parkingPerHousehold,
                c.far AS far,
                c.hall_type AS hallType,
                c.underground_parking_ratio AS undergroundParkingRatio,
                c.ev_charger_count AS evChargerCount,
                c.nearest_subway_name AS nearestSubwayName,
                c.nearest_subway_dist_m AS nearestSubwayDistM,
                c.nearest_elem_dist_m AS nearestElemDistM,
                cat.name AS nearestCatalystName,
                cat.dist_m AS nearestCatalystDistM,
                pk.name AS nearestParkName,
                pk.dist_m AS nearestParkDistM,
                COALESCE(sl.line_cnt, 0) AS subwayLineCount,
                c.ai_catalyst_tags AS aiCatalystTags,
                c.ai_catalyst_summary AS aiCatalystSummary,
                c.academy_count_1km AS academyCount1km,
                ld.latest_deal_ym AS latestDealYm,
                s.area_type AS areaType,
                s.recent_avg_price AS recentAvgPrice,
                s.peak_price_5y AS peakPrice5y,
                s.drop_rate_from_peak AS dropRateFromPeak,
                s.recent_jeonse_avg AS recentJeonseAvg,
                s.jeonse_ratio AS jeonseRatio,
                s.trade_count_6m AS tradeCount6m,
                s.score_price AS scorePrice,
                s.score_location AS scoreLocation,
                s.score_product AS scoreProduct,
                s.score_defense AS scoreDefense,
                s.score_infra AS scoreInfra,
                ROUND(LEAST(100, GREATEST(0,
                    COALESCE(s.score_price, 0) * 0.10 +
                    COALESCE(s.score_location, 0) * 0.30 +
                    COALESCE(s.score_product, 0) * 0.32 +
                    COALESCE(s.score_defense, 0) * 0.08 +
                    COALESCE(s.score_infra, 0) * 0.20
                )), 1) AS totalScore,
                s.avm_predicted_price AS avmPredictedPrice,
                s.avm_undervalued_pct AS avmUndervaluedPct,
                s.ai_summary AS aiSummary,
                NULL::INTEGER AS workDistM,
                ST_Y(c.location) AS lat,
                ST_X(c.location) AS lng
            FROM apt_area_score s
            JOIN apt_complex c ON c.id = s.complex_id
            LEFT JOIN LATERAL (
                SELECT p.name, CAST(ROUND(CAST(ST_Distance(CAST(c.location AS geography), CAST(p.location AS geography)) AS NUMERIC)) AS INTEGER) AS dist_m
                FROM poi_place p
                WHERE p.category = 'FUTURE_RAIL' AND c.location IS NOT NULL
                ORDER BY c.location <-> p.location
                LIMIT 1
            ) cat ON TRUE
            LEFT JOIN LATERAL (
                SELECT p.name, CAST(ROUND(CAST(ST_Distance(CAST(c.location AS geography), CAST(p.location AS geography)) AS NUMERIC)) AS INTEGER) AS dist_m
                FROM poi_place p
                WHERE p.category = 'PARK' AND c.location IS NOT NULL
                ORDER BY c.location <-> p.location
                LIMIT 1
            ) pk ON TRUE
            LEFT JOIN LATERAL (
                SELECT CAST(COUNT(DISTINCT p.sub_info) AS INTEGER) AS line_cnt
                FROM poi_place p
                WHERE p.category = 'SUBWAY' AND c.location IS NOT NULL
                  AND ST_DWithin(c.location, p.location, 0.010)
                  AND ST_DWithin(CAST(c.location AS geography), CAST(p.location AS geography), 800)
            ) sl ON TRUE
            LEFT JOIN LATERAL (
                SELECT TO_CHAR(MAX(t.deal_date), 'YY.MM') AS latest_deal_ym
                FROM apt_trade_history t
                WHERE t.complex_id = c.id AND t.area_type = s.area_type AND COALESCE(t.is_canceled, FALSE) = FALSE
            ) ld ON TRUE
            WHERE REPLACE(c.apt_name, ' ', '') ILIKE :q
               OR REPLACE(c.umd_nm || c.apt_name, ' ', '') ILIKE :q
            ORDER BY
                CASE WHEN REPLACE(c.apt_name, ' ', '') ILIKE :exactPrefix THEN 0 ELSE 1 END,
                COALESCE(c.total_households, 0) DESC,
                s.trade_count_6m DESC,
                s.area_type ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<RankedComplexRow> searchComplexesByKeyword(
            @Param("q") String q,
            @Param("exactPrefix") String exactPrefix,
            @Param("limit") int limit
    );

    /**
     * 5대 종합 가치 + 호재(GTX/철도예정역 · 재건축/1기신도시 · 초품아/학군 · 핵심업무지구 접근성) 스코어 재계산
     */
    @Modifying
    @Query(value = """
            INSERT INTO apt_area_score (
                complex_id, area_type, recent_avg_price, peak_price_5y, drop_rate_from_peak,
                recent_jeonse_avg, jeonse_ratio, trade_count_6m,
                score_price, score_location, score_product, score_defense, score_infra, updated_at
            )
            WITH trade_agg AS (
                SELECT
                    t.complex_id,
                    t.area_type,
                    -- 최근 90일 -> 180일 -> 365일 중앙값(Median)으로 저층 급매·이상치 왜곡 제거
                    COALESCE(
                        ROUND(PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY t.deal_amount) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '90 days'))::BIGINT,
                        ROUND(PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY t.deal_amount) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '180 days'))::BIGINT,
                        ROUND(PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY t.deal_amount) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '365 days'))::BIGINT
                    ) AS recent_avg_price,
                    ROUND(PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY t.deal_amount) FILTER (
                        WHERE t.deal_date >= CURRENT_DATE - INTERVAL '18 months'
                          AND t.deal_date < CURRENT_DATE - INTERVAL '6 months'
                    ))::BIGINT AS prev_year_avg_price,
                    MAX(t.deal_amount) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '5 years')::BIGINT AS peak_price_5y,
                    COUNT(*) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '180 days')::INT AS trade_count_6m
                FROM apt_trade_history t
                WHERE COALESCE(t.is_canceled, FALSE) = FALSE
                GROUP BY t.complex_id, t.area_type
                HAVING COALESCE(
                    ROUND(PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY t.deal_amount) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '90 days'))::BIGINT,
                    ROUND(PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY t.deal_amount) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '180 days'))::BIGINT,
                    ROUND(PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY t.deal_amount) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '365 days'))::BIGINT
                ) IS NOT NULL
            ),
            rent_agg AS (
                SELECT
                    r.complex_id,
                    r.area_type,
                    ROUND(AVG(r.deposit) FILTER (WHERE r.monthly_rent = 0 AND r.deal_date >= CURRENT_DATE - INTERVAL '180 days'))::BIGINT AS recent_jeonse_avg
                FROM apt_rent_history r
                GROUP BY r.complex_id, r.area_type
            ),
            metro_price_agg AS (
                SELECT
                    AVG(ta.recent_avg_price::NUMERIC / NULLIF(ta.area_type, 0)) AS metro_avg_ppsm
                FROM trade_agg ta
            ),
            umd_price_agg AS (
                SELECT
                    c.sgg_cd,
                    c.umd_nm,
                    AVG(ta.recent_avg_price::NUMERIC / NULLIF(ta.area_type, 0)) AS umd_avg_ppsm
                FROM trade_agg ta
                JOIN apt_complex c ON c.id = ta.complex_id
                GROUP BY c.sgg_cd, c.umd_nm
            ),
            catalyst_agg AS (
                SELECT
                    c.id AS complex_id,
                    rail.dist_m AS rail_dist_m,
                    COALESCE(sl.line_cnt, 0) AS subway_line_cnt,
                    COALESCE(sl.golden_bonus, 0) AS golden_line_bonus,
                    -- 핵심 4대 업무지구(강남·여의도·광화문·판교) 중 최단 직선거리(m)
                    CASE WHEN c.location IS NOT NULL THEN
                        LEAST(
                            ST_Distance(c.location::geography, ST_SetSRID(ST_MakePoint(127.0276, 37.4979), 4326)::geography),
                            ST_Distance(c.location::geography, ST_SetSRID(ST_MakePoint(126.9242, 37.5216), 4326)::geography),
                            ST_Distance(c.location::geography, ST_SetSRID(ST_MakePoint(126.9769, 37.5759), 4326)::geography),
                            ST_Distance(c.location::geography, ST_SetSRID(ST_MakePoint(127.1112, 37.3948), 4326)::geography)
                        )
                    ELSE NULL END AS job_dist_m,
                    -- 한강변 최단 직선거리(m) — 한강생활권 프리미엄 산정용
                    CASE WHEN c.location IS NOT NULL THEN
                        ST_Distance(
                            c.location::geography,
                            ST_SetSRID(ST_GeomFromText('LINESTRING(126.815 37.584, 126.865 37.567, 126.900 37.547, 126.925 37.535, 126.955 37.523, 126.985 37.515, 127.015 37.522, 127.045 37.533, 127.075 37.527, 127.105 37.528, 127.125 37.545, 127.155 37.568)'), 4326)::geography
                        )
                    ELSE NULL END AS han_river_dist_m,
                    -- 반경 1km 이내 중·고등학교 수 및 명문 학군 퀄리티 학교 수
                    COALESCE(sch.mid_high_cnt, 0) AS mid_high_cnt,
                    COALESCE(sch.quality_school_cnt, 0) AS quality_school_cnt,
                    -- 반경 500m 이내 주요 도시공원(공세권) 개수
                    COALESCE(pk.park_cnt, 0) AS park_cnt
                FROM apt_complex c
                LEFT JOIN LATERAL (
                    SELECT ROUND(ST_Distance(c.location::geography, p.location::geography))::INT AS dist_m
                    FROM poi_place p
                    WHERE p.category = 'FUTURE_RAIL' AND c.location IS NOT NULL
                    ORDER BY c.location <-> p.location
                    LIMIT 1
                ) rail ON TRUE
                LEFT JOIN LATERAL (
                    SELECT
                        COUNT(DISTINCT p.sub_info)::INT AS line_cnt,
                        MAX(CASE
                            WHEN p.sub_info ~ '(2호선|3호선|7호선|9호선|신분당)' THEN 5
                            WHEN p.sub_info ~ '(4호선|5호선|수인분당|분당선|공항)' THEN 2
                            ELSE 0
                        END)::INT AS golden_bonus
                    FROM poi_place p
                    WHERE p.category = 'SUBWAY'
                      AND c.location IS NOT NULL
                      AND ST_DWithin(c.location, p.location, 0.010)
                      AND ST_DWithin(c.location::geography, p.location::geography, 800)
                ) sl ON TRUE
                LEFT JOIN LATERAL (
                    SELECT
                        COUNT(*)::INT AS mid_high_cnt,
                        COUNT(*) FILTER (WHERE COALESCE(p.quality_score, 0) >= 85)::INT AS quality_school_cnt
                    FROM poi_place p
                    WHERE p.category IN ('MID_SCHOOL', 'HIGH_SCHOOL')
                      AND c.location IS NOT NULL
                      AND ST_DWithin(c.location, p.location, 0.012)
                      AND ST_DWithin(c.location::geography, p.location::geography, 1000)
                ) sch ON TRUE
                LEFT JOIN LATERAL (
                    SELECT COUNT(*)::INT AS park_cnt
                    FROM poi_place p
                    WHERE p.category = 'PARK'
                      AND c.location IS NOT NULL
                      AND ST_DWithin(c.location, p.location, 0.007)
                      AND ST_DWithin(c.location::geography, p.location::geography, 500)
                ) pk ON TRUE
            )
            SELECT
                ta.complex_id,
                ta.area_type,
                ta.recent_avg_price,
                COALESCE(ta.peak_price_5y, ta.recent_avg_price) AS peak_price_5y,
                CASE
                    WHEN COALESCE(ta.peak_price_5y, 0) > 0
                    THEN ROUND(((ta.peak_price_5y - ta.recent_avg_price)::NUMERIC / ta.peak_price_5y) * 100, 2)
                    ELSE 0
                END AS drop_rate_from_peak,
                ra.recent_jeonse_avg,
                CASE
                    WHEN ra.recent_jeonse_avg IS NOT NULL AND ta.recent_avg_price > 0
                    THEN ROUND((ra.recent_jeonse_avg::NUMERIC / ta.recent_avg_price) * 100, 2)
                    ELSE NULL
                END AS jeonse_ratio,
                ta.trade_count_6m,
                -- 1) 저평가 + 시세 반등 모멘텀 (5년 전고점 하락률 + 최근 1년 대비 반등 추세, 45~100)
                LEAST(100, GREATEST(45,
                    55 +
                    COALESCE(
                        CASE WHEN ta.peak_price_5y > 0 THEN ((ta.peak_price_5y - ta.recent_avg_price)::NUMERIC / ta.peak_price_5y) * 175 ELSE 0 END,
                        0
                    ) +
                    (CASE
                        WHEN ta.prev_year_avg_price IS NOT NULL AND ta.prev_year_avg_price > 0
                             AND ta.recent_avg_price > ta.prev_year_avg_price
                        THEN LEAST(8, ((ta.recent_avg_price - ta.prev_year_avg_price)::NUMERIC / ta.prev_year_avg_price) * 80)
                        WHEN ta.prev_year_avg_price IS NOT NULL AND ta.prev_year_avg_price > 0
                             AND ((ta.recent_avg_price - ta.prev_year_avg_price)::NUMERIC / ta.prev_year_avg_price) < -0.05
                        THEN -4
                        ELSE 0
                    END)
                ))::NUMERIC(5,2) AS score_price,
                -- 2) 입지·급지 위상(법정동 평당가) + 핵심업무지구 직주근접 + 역세권/환승/황금노선 + AI호재/GTX (0~100)
                LEAST(100, GREATEST(35,
                    -- 2-1) 법정동 실거래 평당가 급지 위상 (수도권 평균 대비, 4~28점)
                    LEAST(28, GREATEST(4,
                        ROUND((COALESCE(up.umd_avg_ppsm / NULLIF(mp.metro_avg_ppsm, 0), 1.0) - 0.50) * 28)
                    )) +
                    -- 2-2) 핵심 4대 업무지구(강남·여의도·광화문·판교) 직주근접 (0~20점)
                    (CASE
                        WHEN ca.job_dist_m IS NOT NULL
                        THEN GREATEST(0, 20 - (ca.job_dist_m::NUMERIC / 20000.0) * 20)
                        ELSE 6
                    END) +
                    -- 2-3) 지하철 초역세권(450m 평탄화) + 환승역 + 황금노선 (최대 34점)
                    (CASE
                        WHEN c.nearest_subway_dist_m IS NULL THEN 12
                        WHEN c.nearest_subway_dist_m <= 450 THEN 22
                        ELSE GREATEST(8, 22 - ((c.nearest_subway_dist_m - 450)::NUMERIC / 1000.0) * 14)
                    END) +
                    (CASE
                        WHEN ca.subway_line_cnt >= 3 THEN 8
                        WHEN ca.subway_line_cnt = 2 THEN 5
                        WHEN ca.subway_line_cnt = 1 THEN 2
                        ELSE 0
                    END) +
                    LEAST(4, COALESCE(ca.golden_line_bonus, 0)) +
                    -- 2-4) AI 실시간 뉴스·블로그·카페 호재(최대 12점) + 광역철도 GTX/신노선(최대 6점) + 한강변 프리미엄(최대 6점)
                    LEAST(12, GREATEST(0, COALESCE(c.ai_catalyst_score, 8) * 0.65)) +
                    (CASE
                        WHEN ca.rail_dist_m IS NOT NULL AND ca.rail_dist_m <= 2000
                        THEN GREATEST(0, LEAST(6, (2000 - ca.rail_dist_m)::NUMERIC / 1000.0 * 6))
                        ELSE 0
                    END) +
                    (CASE
                        WHEN ca.han_river_dist_m IS NOT NULL AND ca.han_river_dist_m <= 600 THEN 6
                        WHEN ca.han_river_dist_m IS NOT NULL AND ca.han_river_dist_m <= 1200 THEN 3
                        ELSE 0
                    END)
                ))::NUMERIC(5,2) AS score_location,
                -- 3) 상품성 + 대단지 + 연식/재건축 + 주차 + 지하주차/계단식/전기차 + 구·동 2단계 시세 위상 + 1군 브랜드 (0~100)
                LEAST(100, GREATEST(40,
                    (CASE
                        WHEN c.total_households IS NULL THEN 18
                        WHEN c.total_households >= 3000 THEN 30
                        WHEN c.total_households >= 2000 THEN 27
                        WHEN c.total_households >= 1500 THEN 24
                        WHEN c.total_households >= 1000 THEN 21
                        WHEN c.total_households >= 500 THEN 17
                        WHEN c.total_households >= 300 THEN 13
                        ELSE 8
                    END) +
                    (CASE
                        WHEN c.build_year IS NULL THEN 16
                        WHEN EXTRACT(YEAR FROM CURRENT_DATE) - c.build_year <= 5 THEN 28
                        WHEN EXTRACT(YEAR FROM CURRENT_DATE) - c.build_year <= 10 THEN 25
                        WHEN EXTRACT(YEAR FROM CURRENT_DATE) - c.build_year <= 15 THEN 20
                        WHEN EXTRACT(YEAR FROM CURRENT_DATE) - c.build_year >= 30 AND COALESCE(c.far, 200) <= 180 THEN 27
                        WHEN EXTRACT(YEAR FROM CURRENT_DATE) - c.build_year >= 30 AND COALESCE(c.far, 200) <= 220 THEN 23
                        WHEN EXTRACT(YEAR FROM CURRENT_DATE) - c.build_year >= 30 THEN 19
                        ELSE 14
                    END) +
                    LEAST(12, GREATEST(4, COALESCE(c.parking_per_household, 0.7) * 8)) +
                    (CASE
                        WHEN c.hall_type LIKE '%계단%' THEN 4
                        WHEN c.hall_type LIKE '%혼합%' THEN 2
                        WHEN c.hall_type LIKE '%복도%' THEN -2
                        ELSE 0
                    END) +
                    (CASE
                        WHEN COALESCE(c.underground_parking_ratio, 0) >= 85 THEN 5
                        WHEN COALESCE(c.underground_parking_ratio, 0) >= 50 THEN 2
                        ELSE 0
                    END) +
                    (CASE WHEN COALESCE(c.ev_charger_count, 0) >= 1 THEN 2 ELSE 0 END) +
                    LEAST(22, GREATEST(4,
                        ROUND(
                            (
                                0.7 * COALESCE((ta.recent_avg_price::NUMERIC / NULLIF(ta.area_type, 0)) / NULLIF(mp.metro_avg_ppsm, 0), 1.0) +
                                0.3 * COALESCE((ta.recent_avg_price::NUMERIC / NULLIF(ta.area_type, 0)) / NULLIF(up.umd_avg_ppsm, 0), 1.0)
                                - 0.55
                            ) * 26
                        )
                    )) +
                    (CASE
                        WHEN c.apt_name ~* '(래미안|자이|힐스테이트|디에이치|아크로|롯데캐슬|푸르지오|e편한세상|이편한세상|아이파크|더샵|포레나|르엘|오티에르|써밋|센트레빌|스위첸|sk뷰|위브)'
                        THEN 5
                        ELSE 0
                    END)
                ))::NUMERIC(5,2) AS score_product,
                -- 4) 하락 방어력·환금성 (전세가율 + 거래 회전율 + 대단지 유동성 + 향후 입주물량 공급리스크, 0~100)
                LEAST(100, GREATEST(35,
                    (CASE
                        WHEN ra.recent_jeonse_avg IS NOT NULL AND ta.recent_avg_price > 0
                        THEN LEAST(56, (ra.recent_jeonse_avg::NUMERIC / ta.recent_avg_price) * 82)
                        ELSE 42
                    END) +
                    LEAST(38, ta.trade_count_6m * 4 + CASE WHEN COALESCE(c.total_households, 0) >= 1000 THEN 8 ELSE 0 END) +
                    COALESCE(so.defense_bonus, 0)
                ))::NUMERIC(5,2) AS score_defense,
                -- 5) 생활 인프라 + 초품아(450m 이내 동일 만점) + 명문학군 퀄리티 + 공세권 + 카카오 상권·학원가 (0~100)
                LEAST(100, GREATEST(45,
                    (CASE
                        WHEN c.nearest_elem_dist_m IS NULL THEN 34
                        WHEN c.nearest_elem_dist_m <= 450 THEN 52
                        ELSE GREATEST(26, 52 - ((c.nearest_elem_dist_m - 450)::NUMERIC / 1000.0) * 28)
                    END) +
                    LEAST(14, ca.mid_high_cnt * 2.5) +
                    (CASE WHEN ca.quality_school_cnt >= 1 THEN 6 ELSE 0 END) +
                    (CASE
                        WHEN ca.park_cnt >= 2 THEN 12
                        WHEN ca.park_cnt = 1 THEN 8
                        ELSE 0
                    END) +
                    (CASE
                        WHEN c.academy_count_1km IS NULL THEN 7
                        ELSE
                            (CASE WHEN COALESCE(c.mart_count_1km, 0) >= 1 THEN 4 ELSE 0 END) +
                            (CASE WHEN COALESCE(c.hospital_count_1km, 0) >= 5 THEN 4 WHEN COALESCE(c.hospital_count_1km, 0) >= 1 THEN 2 ELSE 0 END) +
                            (CASE WHEN c.academy_count_1km >= 30 THEN 8 WHEN c.academy_count_1km >= 15 THEN 5 WHEN c.academy_count_1km >= 5 THEN 3 ELSE 1 END)
                    END)
                ))::NUMERIC(5,2) AS score_infra,
                NOW()
            FROM trade_agg ta
            JOIN apt_complex c ON c.id = ta.complex_id
            CROSS JOIN metro_price_agg mp
            LEFT JOIN umd_price_agg up ON up.sgg_cd = c.sgg_cd AND up.umd_nm = c.umd_nm
            LEFT JOIN sgg_supply_outlook so ON so.sgg_cd = c.sgg_cd
            LEFT JOIN rent_agg ra ON ra.complex_id = ta.complex_id AND ra.area_type = ta.area_type
            LEFT JOIN catalyst_agg ca ON ca.complex_id = ta.complex_id
            ON CONFLICT (complex_id, area_type) DO UPDATE SET
                recent_avg_price = EXCLUDED.recent_avg_price,
                peak_price_5y = EXCLUDED.peak_price_5y,
                drop_rate_from_peak = EXCLUDED.drop_rate_from_peak,
                recent_jeonse_avg = EXCLUDED.recent_jeonse_avg,
                jeonse_ratio = EXCLUDED.jeonse_ratio,
                trade_count_6m = EXCLUDED.trade_count_6m,
                score_price = EXCLUDED.score_price,
                score_location = EXCLUDED.score_location,
                score_product = EXCLUDED.score_product,
                score_defense = EXCLUDED.score_defense,
                score_infra = EXCLUDED.score_infra,
                updated_at = NOW()
            """, nativeQuery = true)
    int recalculateAllAreaScores();
}
