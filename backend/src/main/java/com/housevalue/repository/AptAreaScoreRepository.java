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
        String getNearestSubwayName();
        Integer getNearestSubwayDistM();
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
        String getAiSummary();
        Double getLat();
        Double getLng();
    }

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
                c.nearest_subway_name AS nearestSubwayName,
                c.nearest_subway_dist_m AS nearestSubwayDistM,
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
                    (COALESCE(s.score_price, 0) * :wPrice) +
                    (COALESCE(s.score_location, 0) * :wLocation) +
                    (COALESCE(s.score_product, 0) * :wProduct) +
                    (COALESCE(s.score_defense, 0) * :wDefense) +
                    (COALESCE(s.score_infra, 0) * :wInfra),
                    1
                ) AS totalScore,
                s.ai_summary AS aiSummary,
                ST_Y(c.location) AS lat,
                ST_X(c.location) AS lng
            FROM apt_area_score s
            JOIN apt_complex c ON c.id = s.complex_id
            WHERE s.recent_avg_price BETWEEN :minPrice AND :maxPrice
              AND (:areaMin IS NULL OR s.area_type >= :areaMin)
              AND (:areaMax IS NULL OR s.area_type <= :areaMax)
              AND (:sggPrefix IS NULL OR c.sgg_cd LIKE :sggPrefix)
            ORDER BY totalScore DESC, s.trade_count_6m DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<RankedComplexRow> findRankedTopComplexes(
            @Param("minPrice") long minPrice,
            @Param("maxPrice") long maxPrice,
            @Param("areaMin") Integer areaMin,
            @Param("areaMax") Integer areaMax,
            @Param("sggPrefix") String sggPrefix,
            @Param("wPrice") double wPrice,
            @Param("wLocation") double wLocation,
            @Param("wProduct") double wProduct,
            @Param("wDefense") double wDefense,
            @Param("wInfra") double wInfra,
            @Param("limit") int limit
    );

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
                    ROUND(AVG(t.deal_amount) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '180 days'))::BIGINT AS recent_avg_price,
                    MAX(t.deal_amount) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '5 years')::BIGINT AS peak_price_5y,
                    COUNT(*) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '180 days')::INT AS trade_count_6m
                FROM apt_trade_history t
                WHERE COALESCE(t.is_canceled, FALSE) = FALSE
                GROUP BY t.complex_id, t.area_type
                HAVING ROUND(AVG(t.deal_amount) FILTER (WHERE t.deal_date >= CURRENT_DATE - INTERVAL '180 days')) IS NOT NULL
            ),
            rent_agg AS (
                SELECT
                    r.complex_id,
                    r.area_type,
                    ROUND(AVG(r.deposit) FILTER (WHERE r.monthly_rent = 0 AND r.deal_date >= CURRENT_DATE - INTERVAL '180 days'))::BIGINT AS recent_jeonse_avg
                FROM apt_rent_history r
                GROUP BY r.complex_id, r.area_type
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
                -- 1) 저평가 점수 (전고점 대비 하락률 기반, 0~100)
                LEAST(100, GREATEST(40, 55 + COALESCE(
                    CASE WHEN ta.peak_price_5y > 0 THEN ((ta.peak_price_5y - ta.recent_avg_price)::NUMERIC / ta.peak_price_5y) * 180 ELSE 0 END,
                    0
                )))::NUMERIC(5,2) AS score_price,
                -- 2) 입지·역세권 점수 (0~100)
                CASE
                    WHEN c.nearest_subway_dist_m IS NULL THEN 68
                    WHEN c.nearest_subway_dist_m <= 350 THEN 96
                    WHEN c.nearest_subway_dist_m <= 600 THEN 86
                    WHEN c.nearest_subway_dist_m <= 900 THEN 75
                    ELSE 60
                END::NUMERIC(5,2) AS score_location,
                -- 3) 상품성 점수 (세대수 + 연식 U자형 모델 + 주차, 0~100)
                LEAST(100, GREATEST(45,
                    (CASE
                        WHEN COALESCE(c.total_households, 0) >= 1000 THEN 45
                        WHEN COALESCE(c.total_households, 0) >= 500 THEN 36
                        WHEN COALESCE(c.total_households, 0) >= 300 THEN 28
                        ELSE 20
                    END) +
                    (CASE
                        WHEN c.build_year IS NULL THEN 25
                        WHEN EXTRACT(YEAR FROM CURRENT_DATE) - c.build_year <= 10 THEN 40
                        WHEN EXTRACT(YEAR FROM CURRENT_DATE) - c.build_year >= 30 AND COALESCE(c.far, 250) <= 210 THEN 38
                        WHEN EXTRACT(YEAR FROM CURRENT_DATE) - c.build_year <= 20 THEN 26
                        ELSE 20
                    END) +
                    (CASE
                        WHEN COALESCE(c.parking_per_household, 0) >= 1.3 THEN 15
                        WHEN COALESCE(c.parking_per_household, 0) >= 1.0 THEN 10
                        ELSE 5
                    END)
                ))::NUMERIC(5,2) AS score_product,
                -- 4) 하락 방어력·환금성 점수 (전세가율 + 거래량, 0~100)
                LEAST(100, GREATEST(40,
                    (CASE
                        WHEN ra.recent_jeonse_avg IS NOT NULL AND ta.recent_avg_price > 0
                        THEN LEAST(60, (ra.recent_jeonse_avg::NUMERIC / ta.recent_avg_price) * 85)
                        ELSE 42
                    END) +
                    LEAST(40, ta.trade_count_6m * 4)
                ))::NUMERIC(5,2) AS score_defense,
                -- 5) 생활 인프라 기본 점수 (초품아 가산)
                CASE
                    WHEN c.nearest_elem_dist_m IS NOT NULL AND c.nearest_elem_dist_m <= 400 THEN 90
                    WHEN c.nearest_elem_dist_m IS NOT NULL AND c.nearest_elem_dist_m <= 800 THEN 78
                    ELSE 70
                END::NUMERIC(5,2) AS score_infra,
                NOW()
            FROM trade_agg ta
            JOIN apt_complex c ON c.id = ta.complex_id
            LEFT JOIN rent_agg ra ON ra.complex_id = ta.complex_id AND ra.area_type = ta.area_type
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
