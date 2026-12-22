package com.company.logicstic.repository;

import com.company.logicstic.entity.Load;
import jakarta.persistence.LockModeType;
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

public interface LoadRepository extends JpaRepository<Load, UUID> {

    boolean existsByCustomerId(UUID customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Load l WHERE l.id = :id")
    Optional<Load> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"customer", "assignedTruck", "assignedDispatcher"})
    @Override
    Optional<Load> findById(UUID id);

    @EntityGraph(attributePaths = {"customer", "assignedTruck", "assignedDispatcher"})
    @Query("""
            SELECT l FROM Load l
            WHERE (:search IS NULL
                   OR LOWER(l.name) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(l.externalBrokerReference) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))
              AND (:status IS NULL OR l.status = :status)
              AND (:customerId IS NULL OR l.customer.id = :customerId)
              AND (:truckId IS NULL OR l.assignedTruck.id = :truckId)
              AND (:dispatcherId IS NULL OR l.assignedDispatcher.id = :dispatcherId)
            """)
    Page<Load> search(
            @Param("search") String search,
            @Param("status") String status,
            @Param("customerId") UUID customerId,
            @Param("truckId") UUID truckId,
            @Param("dispatcherId") UUID dispatcherId,
            Pageable pageable);

    /**
     * Unassigned loads ordered by the earliest due date, so callers can apply a
     * limit in the database instead of loading every load into memory.
     */
    @Query("""
            SELECT l FROM Load l
            WHERE l.assignedTruck IS NULL
            ORDER BY CASE WHEN l.requestedDeliveryDate IS NULL THEN 1 ELSE 0 END,
                     l.requestedDeliveryDate ASC,
                     l.number ASC
            """)
    List<Load> findUnassigned(Pageable pageable);

    @Query("""
            SELECT COUNT(l) > 0 FROM Load l
            WHERE l.assignedTruck.id = :truckId
              AND l.id <> :loadId
              AND l.status NOT IN ('DELIVERED', 'CANCELLED')
            """)
    boolean existsActiveLoadForTruck(@Param("truckId") UUID truckId, @Param("loadId") UUID loadId);

    @EntityGraph(attributePaths = "assignedTruck")
    @Query("SELECT l FROM Load l WHERE l.id IN :ids")
    List<Load> findAllWithAssignedTruckByIdIn(@Param("ids") Collection<UUID> ids);

    /** Bulk form of {@link #existsActiveLoadForTruck}: the given trucks that are busy on another active load. */
    @Query("""
            SELECT DISTINCT l.assignedTruck.id FROM Load l
            WHERE l.assignedTruck.id IN :truckIds
              AND l.id <> :loadId
              AND l.status NOT IN ('DELIVERED', 'CANCELLED')
            """)
    List<UUID> findTruckIdsWithActiveLoad(@Param("truckIds") Collection<UUID> truckIds, @Param("loadId") UUID loadId);

    /** When a load was picked up, due and delivered; the first two can be missing. */
    record DeliveryTimes(OffsetDateTime pickedUpAt, OffsetDateTime requestedDeliveryDate, OffsetDateTime deliveredAt) {}

    /** Every load delivered from {@code from} until just before {@code to}; a null end is open. */
    @Query("""
            SELECT new com.company.logicstic.repository.LoadRepository$DeliveryTimes(
                l.pickedUpAt, l.requestedDeliveryDate, l.deliveredAt)
            FROM Load l
            WHERE l.deliveredAt IS NOT NULL
              AND (CAST(:from AS string) IS NULL OR l.deliveredAt >= :from)
              AND (CAST(:to AS string) IS NULL OR l.deliveredAt < :to)
            """)
    List<DeliveryTimes> findDeliveryTimes(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);
}
