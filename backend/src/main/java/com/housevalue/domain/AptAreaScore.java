package com.housevalue.domain;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "apt_area_score")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AptAreaScore {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "complex_id", nullable = false)
    private Long complexId;

    @Column(name = "area_type", nullable = false)
    private Short areaType;

    @Column(name = "recent_avg_price", nullable = false)
    private Long recentAvgPrice;

    @Column(name = "peak_price_5y")
    private Long peakPrice5y;

    @Column(name = "drop_rate_from_peak", precision = 5, scale = 2)
    private BigDecimal dropRateFromPeak;

    @Column(name = "recent_jeonse_avg")
    private Long recentJeonseAvg;

    @Column(name = "jeonse_ratio", precision = 5, scale = 2)
    private BigDecimal jeonseRatio;

    @Column(name = "trade_count_6m")
    private Integer tradeCount6m;

    @Column(name = "score_price", precision = 5, scale = 2)
    private BigDecimal scorePrice;

    @Column(name = "score_location", precision = 5, scale = 2)
    private BigDecimal scoreLocation;

    @Column(name = "score_product", precision = 5, scale = 2)
    private BigDecimal scoreProduct;

    @Column(name = "score_defense", precision = 5, scale = 2)
    private BigDecimal scoreDefense;

    @Column(name = "score_infra", precision = 5, scale = 2)
    private BigDecimal scoreInfra;

    @Column(name = "ai_summary", columnDefinition = "TEXT")
    private String aiSummary;

    @Column(name = "ai_summary_updated_at")
    private LocalDateTime aiSummaryUpdatedAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
