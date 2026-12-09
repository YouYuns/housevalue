package com.housevalue.repository;

import com.housevalue.domain.LoanPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanPolicyRepository extends JpaRepository<LoanPolicy, String> {
}
