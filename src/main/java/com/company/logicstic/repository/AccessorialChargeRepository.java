package com.company.logicstic.repository;

import com.company.logicstic.entity.AccessorialCharge;
import jakarta.persistence.LockModeType;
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
import org.springframework.stereotype.Repository;

@Repository
public interface AccessorialChargeRepository extends JpaRepository<AccessorialCharge, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AccessorialCharge a WHERE a.id = :id")
    Optional<AccessorialCharge> findByIdForUpdate(@Param("id") UUID id);

    List<AccessorialCharge> findByLoadId(UUID loadId);

    @EntityGraph(attributePaths = {"load", "trip", "tripStop"})
    Page<AccessorialCharge> findPageByLoadId(UUID loadId, Pageable pageable);

    List<AccessorialCharge> findByTripId(UUID tripId);
}
