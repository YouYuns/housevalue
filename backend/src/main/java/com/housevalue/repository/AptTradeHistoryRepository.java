package com.housevalue.repository;

import com.housevalue.domain.AptTradeHistory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AptTradeHistoryRepository extends JpaRepository<AptTradeHistory, Long> {
    boolean existsByRawHash(String rawHash);
}
