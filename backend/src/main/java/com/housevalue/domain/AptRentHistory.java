package com.housevalue.domain;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "apt_rent_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AptRentHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "complex_id", nullable = false)
    private Long complexId;

    @Column(name = "exclu_use_ar", nullable = false, precision = 7, scale = 2)
    private BigDecimal excluUseAr;

    @Column(name = "area_type", nullable = false)
    private Short areaType;

    @Column(name = "deposit", nullable = false)
    private Long deposit;

    @Column(name = "monthly_rent")
    private Integer monthlyRent;

    @Column(name = "deal_date", nullable = false)
    private LocalDate dealDate;

    @Column(name = "floor")
    private Short floor;

    @Column(name = "raw_hash", unique = true, nullable = false, length = 64)
    private String rawHash;
}
