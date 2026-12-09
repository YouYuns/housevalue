package com.housevalue.domain;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "loan_policy")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoanPolicy {

    @Id
    @Column(name = "code", length = 40)
    private String code;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "annual_rate", nullable = false, precision = 4, scale = 2)
    private BigDecimal annualRate;

    @Column(name = "max_loan_manwon", nullable = false)
    private Long maxLoanManwon;

    @Column(name = "max_house_manwon", nullable = false)
    private Long maxHouseManwon;

    @Column(name = "max_area_m2", nullable = false)
    private Integer maxAreaM2;

    @Column(name = "ltv_first_time", nullable = false, precision = 4, scale = 2)
    private BigDecimal ltvFirstTime;

    @Column(name = "ltv_normal", nullable = false, precision = 4, scale = 2)
    private BigDecimal ltvNormal;

    @Column(name = "income_ratio_limit", nullable = false, precision = 4, scale = 2)
    private BigDecimal incomeRatioLimit;

    @Column(name = "ratio_type", nullable = false, length = 10)
    private String ratioType;

    @Column(name = "summary", length = 200)
    private String summary;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
