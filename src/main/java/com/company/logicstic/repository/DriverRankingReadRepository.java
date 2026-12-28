package com.company.logicstic.repository;

import com.company.logicstic.entity.Load;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * The totals behind the driver ranking, added up in the database. {@code from} is included and {@code to}
 * is not. A load belongs to the drivers of its truck, so its totals come by truck.
 */
public interface DriverRankingReadRepository extends Repository<Load, UUID> {

    /** Either driver may be null. */
    record TruckDrivers(UUID truckId, UUID mainDriverId, UUID secondaryDriverId) {}

    record DriverMiles(UUID driverId, BigDecimal miles) {}

    record TruckDeliveries(UUID truckId, long delivered, long onTime) {}

    record TruckExceptions(UUID truckId, long exceptions) {}

    record TruckInvoices(UUID truckId, String status, String currency, BigDecimal subtotal) {}

    @Query("""
            SELECT new com.company.logicstic.repository.DriverRankingReadRepository$TruckDrivers(
                t.id, t.mainDriver.id, t.secondaryDriver.id)
            FROM Truck t
            WHERE t.mainDriver IS NOT NULL OR t.secondaryDriver IS NOT NULL
            """)
    List<TruckDrivers> findTruckDrivers();

    /** Actual miles of the trips each driver was assigned to; a trip without any time always counts. */
    @Query("""
            SELECT new com.company.logicstic.repository.DriverRankingReadRepository$DriverMiles(
                a.driver.id, SUM(t.actualDistanceMiles))
            FROM TripDriverAssignment a
            JOIN a.trip t
            WHERE t.actualDistanceMiles IS NOT NULL
              AND (COALESCE(t.completedAt, t.dispatchedAt) IS NULL
                   OR (COALESCE(t.completedAt, t.dispatchedAt) >= :from
                       AND COALESCE(t.completedAt, t.dispatchedAt) < :to))
            GROUP BY a.driver.id
            """)
    List<DriverMiles> sumMilesByDriver(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** A load without a requested delivery date is delivered, but never on time. */
    @Query("""
            SELECT new com.company.logicstic.repository.DriverRankingReadRepository$TruckDeliveries(
                l.assignedTruck.id,
                COUNT(l),
                SUM(CASE WHEN l.deliveredAt <= l.requestedDeliveryDate THEN 1 ELSE 0 END))
            FROM Load l
            WHERE l.assignedTruck IS NOT NULL
              AND l.deliveredAt >= :from
              AND l.deliveredAt < :to
            GROUP BY l.assignedTruck.id
            """)
    List<TruckDeliveries> countDeliveriesByTruck(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    @Query("""
            SELECT new com.company.logicstic.repository.DriverRankingReadRepository$TruckExceptions(
                l.assignedTruck.id, COUNT(e))
            FROM LoadException e
            JOIN e.load l
            WHERE l.assignedTruck IS NOT NULL
              AND l.deliveredAt >= :from
              AND l.deliveredAt < :to
            GROUP BY l.assignedTruck.id
            """)
    List<TruckExceptions> countExceptionsByTruck(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /**
     * Subtotals of the invoices of the delivered loads, credit notes taken off. The caller picks the
     * statuses and the currency that count, so that rule stays in one place.
     */
    @Query("""
            SELECT new com.company.logicstic.repository.DriverRankingReadRepository$TruckInvoices(
                l.assignedTruck.id,
                i.status,
                i.subtotalCurrency,
                SUM(CASE WHEN i.invoicePurpose = 'CREDIT' THEN -i.subtotalAmount ELSE i.subtotalAmount END))
            FROM Invoice i
            JOIN i.load l
            WHERE l.assignedTruck IS NOT NULL
              AND l.deliveredAt >= :from
              AND l.deliveredAt < :to
            GROUP BY l.assignedTruck.id, i.status, i.subtotalCurrency
            """)
    List<TruckInvoices> sumInvoicesByTruck(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);
}
