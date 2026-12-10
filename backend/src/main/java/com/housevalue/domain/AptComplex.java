package com.housevalue.domain;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "apt_complex")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AptComplex {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "apt_seq", unique = true, nullable = false, length = 30)
    private String aptSeq;

    @Column(name = "kapt_code", unique = true, length = 20)
    private String kaptCode;

    @Column(name = "apt_name", nullable = false, length = 100)
    private String aptName;

    @Column(name = "sgg_cd", nullable = false, length = 5)
    private String sggCd;

    @Column(name = "umd_nm", nullable = false, length = 50)
    private String umdNm;

    @Column(name = "jibun", length = 30)
    private String jibun;

    @Column(name = "road_address", length = 200)
    private String roadAddress;

    @Column(name = "build_year")
    private Short buildYear;

    @Column(name = "total_households")
    private Integer totalHouseholds;

    @Column(name = "total_parking")
    private Integer totalParking;

    @Column(name = "parking_per_household", precision = 4, scale = 2)
    private BigDecimal parkingPerHousehold;

    @Column(name = "far", precision = 6, scale = 2)
    private BigDecimal far;

    @Column(name = "bcr", precision = 5, scale = 2)
    private BigDecimal bcr;

    @Column(name = "nearest_subway_name", length = 50)
    private String nearestSubwayName;

    @Column(name = "nearest_subway_dist_m")
    private Integer nearestSubwayDistM;

    @Column(name = "nearest_elem_dist_m")
    private Integer nearestElemDistM;

    @Column(name = "mart_count_1km")
    private Integer martCount1km;

    @Column(name = "hospital_count_1km")
    private Integer hospitalCount1km;

    @Column(name = "academy_count_1km")
    private Integer academyCount1km;

    @Column(name = "hall_type", length = 30)
    private String hallType;

    @Column(name = "underground_parking_ratio", precision = 5, scale = 2)
    private BigDecimal undergroundParkingRatio;

    @Column(name = "ev_charger_count")
    private Integer evChargerCount;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
