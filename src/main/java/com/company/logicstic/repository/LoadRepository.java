package com.company.logicstic.repository;

import com.company.logicstic.entity.Load;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface LoadRepository extends JpaRepository<Load, UUID> {

    boolean existsByCustomerId(UUID customerId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Load l WHERE l.id = :id")
    java.util.Optional<Load> findByIdForUpdate(@Param("id") UUID id);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"customer", "assignedTruck", "assignedDispatcher"})
    @Override
    java.util.Optional<Load> findById(UUID id);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"customer", "assignedTruck", "assignedDispatcher"})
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
            Pageable pageable
    );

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
    java.util.List<Load> findUnassigned(Pageable pageable);

    @Query("""
            SELECT COUNT(l) > 0 FROM Load l
            WHERE l.assignedTruck.id = :truckId
              AND l.id <> :loadId
              AND l.status NOT IN ('DELIVERED', 'CANCELLED')
            """)
    boolean existsActiveLoadForTruck(@Param("truckId") UUID truckId, @Param("loadId") UUID loadId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "assignedTruck")
    @Query("SELECT l FROM Load l WHERE l.id IN :ids")
    java.util.List<Load> findAllWithAssignedTruckByIdIn(@Param("ids") java.util.Collection<UUID> ids);

    /** Bulk form of {@link #existsActiveLoadForTruck}: the given trucks that are busy on another active load. */
    @Query("""
            SELECT DISTINCT l.assignedTruck.id FROM Load l
            WHERE l.assignedTruck.id IN :truckIds
              AND l.id <> :loadId
              AND l.status NOT IN ('DELIVERED', 'CANCELLED')
            """)
    java.util.List<UUID> findTruckIdsWithActiveLoad(@Param("truckIds") java.util.Collection<UUID> truckIds,
                                                    @Param("loadId") UUID loadId);
}
