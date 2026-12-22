package com.company.logicstic.repository;

import com.company.logicstic.entity.DriverPayPolicy;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DriverPayPolicyRepository extends JpaRepository<DriverPayPolicy, UUID> {
    @Override
    @EntityGraph(attributePaths = "driver")
    Page<DriverPayPolicy> findAll(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM DriverPayPolicy p WHERE p.id = :id")
    Optional<DriverPayPolicy> findByIdForUpdate(@Param("id") UUID id);

    Optional<DriverPayPolicy> findTopByPolicyCodeOrderByPolicyVersionDesc(String policyCode);

    @Query("""
            SELECT p FROM DriverPayPolicy p
            WHERE p.active = true AND p.driver.id = :driverId
              AND p.effectiveFrom <= :workDate
            ORDER BY p.effectiveFrom DESC, p.policyVersion DESC
            """)
    List<DriverPayPolicy> findDriverPoliciesAt(@Param("driverId") UUID driverId, @Param("workDate") LocalDate workDate);

    /** Bulk form of {@link #findDriverPoliciesAt}, in the same order within each driver. */
    @Query("""
            SELECT p FROM DriverPayPolicy p
            WHERE p.active = true AND p.driver.id IN :driverIds
              AND p.effectiveFrom <= :workDate
            ORDER BY p.effectiveFrom DESC, p.policyVersion DESC
            """)
    List<DriverPayPolicy> findDriverPoliciesAtForDrivers(
            @Param("driverIds") Collection<UUID> driverIds, @Param("workDate") LocalDate workDate);

    @Query("""
            SELECT p FROM DriverPayPolicy p
            WHERE p.active = true AND p.driver IS NULL
              AND p.effectiveFrom <= :workDate
            ORDER BY p.effectiveFrom DESC, p.policyVersion DESC
            """)
    List<DriverPayPolicy> findDefaultPoliciesAt(@Param("workDate") LocalDate workDate);
}
