package com.company.logicstic.repository;

import com.company.logicstic.entity.Trip;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface TripRepository extends JpaRepository<Trip, UUID> {

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"truck"})
    @Override
    java.util.Optional<Trip> findById(UUID id);

    /** Locks the trip row so stop changes (attach, detach, reorder) on one trip run one at a time. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Trip t WHERE t.id = :id")
    java.util.Optional<Trip> findByIdForUpdate(@Param("id") UUID id);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"truck"})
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
            Pageable pageable
    );

    @Query("""
            SELECT t FROM Trip t
            WHERE t.completedAt >= :from AND t.completedAt < :to
              AND t.cancelledAt IS NULL
            """)
    java.util.List<Trip> findCompletedBetween(
            @Param("from") java.time.OffsetDateTime from,
            @Param("to") java.time.OffsetDateTime to
    );

    @Query("""
            SELECT COUNT(DISTINCT t.truck.id) FROM Trip t
            WHERE t.truck IS NOT NULL
              AND t.dispatchedAt >= :from AND t.dispatchedAt < :to
              AND t.cancelledAt IS NULL
            """)
    long countDistinctTrucksDispatchedBetween(
            @Param("from") java.time.OffsetDateTime from,
            @Param("to") java.time.OffsetDateTime to
    );
}
