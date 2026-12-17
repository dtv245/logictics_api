package com.company.logicstic.repository;

import com.company.logicstic.entity.Load;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Read-only list queries for the dispatch board. Kept separate from the widely used LoadRepository. */
public interface LoadOperationalReadRepository extends Repository<Load, UUID> {

    @EntityGraph(attributePaths = {"customer", "assignedTruck", "assignedDispatcher"})
    @Query(value = """
            SELECT l FROM Load l
            WHERE l.cancelledAt IS NULL
              AND (
                    EXISTS (
                        SELECT e.id FROM LoadException e
                        WHERE e.load.id = l.id AND e.resolvedAt IS NULL
                    )
                    OR (l.pickedUpAt IS NULL AND l.deliveredAt IS NULL
                        AND l.requestedPickupDate IS NOT NULL AND l.requestedPickupDate < :now)
                    OR (l.deliveredAt IS NULL
                        AND l.requestedDeliveryDate IS NOT NULL AND l.requestedDeliveryDate < :now)
              )
            """,
            countQuery = """
            SELECT COUNT(l) FROM Load l
            WHERE l.cancelledAt IS NULL
              AND (
                    EXISTS (
                        SELECT e.id FROM LoadException e
                        WHERE e.load.id = l.id AND e.resolvedAt IS NULL
                    )
                    OR (l.pickedUpAt IS NULL AND l.deliveredAt IS NULL
                        AND l.requestedPickupDate IS NOT NULL AND l.requestedPickupDate < :now)
                    OR (l.deliveredAt IS NULL
                        AND l.requestedDeliveryDate IS NOT NULL AND l.requestedDeliveryDate < :now)
              )
            """)
    Page<Load> findAtRisk(@Param("now") OffsetDateTime now, Pageable pageable);

    /**
     * Active dispatch queue: a load is unassigned when it has no truck and has not
     * reached a terminal state. Delivered, completed and cancelled loads no
     * longer need a dispatcher assignment and must not occupy the operational queue.
     */
    @EntityGraph(attributePaths = {"customer", "assignedTruck", "assignedDispatcher"})
    @Query(value = """
            SELECT l FROM Load l
            WHERE l.assignedTruck IS NULL
              AND l.deliveredAt IS NULL
              AND l.cancelledAt IS NULL
              AND UPPER(l.status) NOT IN ('DELIVERED', 'CANCELLED', 'COMPLETED')
            """,
            countQuery = """
            SELECT COUNT(l) FROM Load l
            WHERE l.assignedTruck IS NULL
              AND l.deliveredAt IS NULL
              AND l.cancelledAt IS NULL
              AND UPPER(l.status) NOT IN ('DELIVERED', 'CANCELLED', 'COMPLETED')
            """)
    Page<Load> findUnassigned(Pageable pageable);
}
