package com.company.logicstic.repository;

import com.company.logicstic.entity.TripDriverAssignment;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TripDriverAssignmentRepository extends JpaRepository<TripDriverAssignment, UUID> {

    @Query("""
            SELECT a FROM TripDriverAssignment a JOIN FETCH a.trip t
            WHERE a.driver.id = :driverId
              AND a.effectiveFrom < :to
              AND (a.effectiveTo IS NULL OR a.effectiveTo >= :from)
            ORDER BY a.effectiveFrom
            """)
    List<TripDriverAssignment> findAssignmentsForDriverPeriod(
            @Param("driverId") UUID driverId, @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    List<TripDriverAssignment> findByTripIdOrderByEffectiveFromDesc(UUID tripId);

    boolean existsByTripId(UUID tripId);

    @EntityGraph(attributePaths = {"trip", "driver"})
    Page<TripDriverAssignment> findPageByTripId(UUID tripId, Pageable pageable);

    @Query("""
            SELECT a FROM TripDriverAssignment a
            WHERE a.driver.id = :driverId
              AND a.effectiveFrom <= :atTime
              AND (a.effectiveTo IS NULL OR a.effectiveTo >= :atTime)
            """)
    List<TripDriverAssignment> findActiveAssignmentsForDriver(
            @Param("driverId") UUID driverId, @Param("atTime") OffsetDateTime atTime);

    /**
     * Whether the driver is on an open trip that is not driven with {@code truckId}, between two times; a
     * null end is open. {@code exceptTripId} may be null.
     */
    @Query("""
            SELECT COUNT(a) > 0 FROM TripDriverAssignment a
            JOIN a.trip trip
            LEFT JOIN trip.truck truck
            WHERE a.driver.id = :driverId
              AND trip.status NOT IN ('COMPLETED', 'CANCELLED')
              AND (:exceptTripId IS NULL OR trip.id <> :exceptTripId)
              AND (truck.id IS NULL OR truck.id <> :truckId)
              AND (a.effectiveTo IS NULL OR a.effectiveTo > :from)
              AND (CAST(:to AS string) IS NULL OR a.effectiveFrom < :to)
            """)
    boolean existsWithAnotherTruck(
            @Param("driverId") UUID driverId,
            @Param("truckId") UUID truckId,
            @Param("exceptTripId") UUID exceptTripId,
            @Param("from") OffsetDateTime from,
            @Param("to") OffsetDateTime to);
}
