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

    boolean existsByKaptCode(String kaptCode);

    List<AptComplex> findBySggCdAndTotalHouseholdsIsNull(String sggCd);

    List<AptComplex> findBySggCdAndFarIsNull(String sggCd);

    @Modifying
    @Query(value = "UPDATE apt_complex SET location = ST_SetSRID(ST_MakePoint(:lng, :lat), 4326), updated_at = NOW() WHERE id = :id", nativeQuery = true)
    void updateLocation(@Param("id") Long id, @Param("lng") double lng, @Param("lat") double lat);

    @Query(value = "SELECT id FROM apt_complex WHERE location IS NULL LIMIT :limit", nativeQuery = true)
    List<Long> findIdsWithoutLocation(@Param("limit") int limit);

    interface ComplexCoordRow {
        Long getId();
        Double getLat();
        Double getLng();
    }

    @Query(value = """
            SELECT id, ST_Y(location) AS lat, ST_X(location) AS lng
            FROM apt_complex
            WHERE location IS NOT NULL
              AND academy_count_1km IS NULL
            ORDER BY COALESCE(total_households, 0) DESC, id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<ComplexCoordRow> findCoordsMissingInfra(@Param("limit") int limit);

    @Modifying
    @Query(value = """
            UPDATE apt_complex
            SET mart_count_1km = :mart,
                hospital_count_1km = :hospital,
                academy_count_1km = :academy,
                updated_at = NOW()
            WHERE id = :id
            """, nativeQuery = true)
    void updateInfraCounts(
            @Param("id") Long id,
            @Param("mart") int mart,
            @Param("hospital") int hospital,
            @Param("academy") int academy
    );

    @Modifying
    @Query(value = """
            WITH nearest AS (
                SELECT
                    c.id,
                    sub.name,
                    ROUND(sub.dist_m)::INT AS dist_m
                FROM apt_complex c
                CROSS JOIN LATERAL (
                    SELECT
                        p.name,
                        ST_Distance(c.location::geography, p.location::geography) AS dist_m
                    FROM poi_place p
                    WHERE p.category = 'SUBWAY'
                    ORDER BY c.location <-> p.location
                    LIMIT 1
                ) sub
                WHERE c.location IS NOT NULL
                  AND (c.nearest_subway_dist_m IS NULL OR c.nearest_subway_name IS NULL)
            )
            UPDATE apt_complex c
            SET nearest_subway_name = n.name,
                nearest_subway_dist_m = n.dist_m,
                updated_at = NOW()
            FROM nearest n
            WHERE c.id = n.id
            """, nativeQuery = true)
    int updateNearestSubwayForMissing();

    @Modifying
    @Query(value = """
            WITH nearest AS (
                SELECT
                    c.id,
                    ROUND(sch.dist_m)::INT AS dist_m
                FROM apt_complex c
                CROSS JOIN LATERAL (
                    SELECT
                        ST_Distance(c.location::geography, p.location::geography) AS dist_m
                    FROM poi_place p
                    WHERE p.category = 'ELEM_SCHOOL'
                    ORDER BY c.location <-> p.location
                    LIMIT 1
                ) sch
                WHERE c.location IS NOT NULL
                  AND c.nearest_elem_dist_m IS NULL
            )
            UPDATE apt_complex c
            SET nearest_elem_dist_m = n.dist_m,
                updated_at = NOW()
            FROM nearest n
            WHERE c.id = n.id
            """, nativeQuery = true)
    int updateNearestElemForMissing();
}
