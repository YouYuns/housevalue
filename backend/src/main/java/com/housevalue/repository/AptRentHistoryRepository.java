package com.housevalue.repository;

import com.housevalue.domain.AptRentHistory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AptRentHistoryRepository extends JpaRepository<AptRentHistory, Long> {
    boolean existsByRawHash(String rawHash);
}
