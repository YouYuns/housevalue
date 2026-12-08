package com.housevalue.repository;

import com.housevalue.domain.AptComplex;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AptComplexRepository extends JpaRepository<AptComplex, Long> {

    Optional<AptComplex> findByAptSeq(String aptSeq);

    Optional<AptComplex> findFirstBySggCdAndUmdNmAndAptName(String sggCd, String umdNm, String aptName);

    @Modifying
    @Query(value = "UPDATE apt_complex SET location = ST_SetSRID(ST_MakePoint(:lng, :lat), 4326), updated_at = NOW() WHERE id = :id", nativeQuery = true)
    void updateLocation(@Param("id") Long id, @Param("lng") double lng, @Param("lat") double lat);

    @Query(value = "SELECT id FROM apt_complex WHERE location IS NULL LIMIT :limit", nativeQuery = true)
    List<Long> findIdsWithoutLocation(@Param("limit") int limit);
}
