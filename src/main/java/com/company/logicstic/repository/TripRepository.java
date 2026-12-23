package com.company.logicstic.repository;

import com.company.logicstic.entity.Trip;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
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

public interface TripRepository extends JpaRepository<Trip, UUID> {

    @EntityGraph(attributePaths = {"truck"})
    @Override
    Optional<Trip> findById(UUID id);

    /** Locks the trip row so stop changes (attach, detach, reorder) on one trip run one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Trip t WHERE t.id = :id")
    Optional<Trip> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"truck"})
    @Query("""
            SELECT t FROM Trip t
            WHERE (:search IS NULL
                   OR LOWER(t.name) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))
              AND (:status IS NULL OR t.status = :status)
              AND (:truckId IS NULL OR t.truck.id = :truckId)
              AND (:loadId IS NULL OR EXISTS (
                    SELECT 1 FROM TripStop s
                    WHERE s.trip = t AND s.load.id = :loadId
              ))
            """)
    Page<Trip> search(
            @Param("search") String search,
            @Param("status") String status,
            @Param("truckId") UUID truckId,
            @Param("loadId") UUID loadId,
            Pageable pageable);

    /** The given trucks that are driving a trip right now. */
    @Query("""
            SELECT DISTINCT t.truck.id FROM Trip t
            WHERE t.truck.id IN :truckIds
              AND t.status IN ('ACTIVE', 'IN_PROGRESS')
            """)
    List<UUID> findTruckIdsUnderWay(@Param("truckIds") Collection<UUID> truckIds);

    /** The trips a truck is planned for but has not left on, oldest first. */
    @Query("SELECT t FROM Trip t WHERE t.truck.id = :truckId AND t.status = 'PLANNED' ORDER BY t.number")
    List<Trip> findPlannedByTruckId(@Param("truckId") UUID truckId);

    @Query("""
            SELECT t FROM Trip t
            WHERE t.completedAt >= :from AND t.completedAt < :to
              AND t.cancelledAt IS NULL
            """)
    List<Trip> findCompletedBetween(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    @Query("""
            SELECT COUNT(DISTINCT t.truck.id) FROM Trip t
            WHERE t.truck IS NOT NULL
              AND t.dispatchedAt >= :from AND t.dispatchedAt < :to
              AND t.cancelledAt IS NULL
            """)
    long countDistinctTrucksDispatchedBetween(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /**
     * Actual miles of every trip dispatched from {@code from} until just before {@code to}, null where
     * they were not recorded; a null end is open.
     */
    @Query("""
            SELECT t.actualDistanceMiles FROM Trip t
            WHERE t.dispatchedAt IS NOT NULL
              AND (CAST(:from AS string) IS NULL OR t.dispatchedAt >= :from)
              AND (CAST(:to AS string) IS NULL OR t.dispatchedAt < :to)
            """)
    List<BigDecimal> findActualMilesDispatchedBetween(
            @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);
}
