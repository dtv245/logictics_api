package com.company.logicstic.repository;

import com.company.logicstic.entity.Invoice;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.ShipmentCost;
import com.company.logicstic.entity.TripStop;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Everything the lane and truck profitability reports read, one query for each kind of row however many
 * loads there are. With {@code everyLoad} all of them count, delivered or not; otherwise only the loads
 * delivered at or after {@code from} and before {@code to}.
 */
public interface ProfitabilityReadRepository extends Repository<Load, UUID> {

    /** A load that has a stop on a trip. */
    record TripLoad(UUID tripId, UUID loadId) {}

    @Query("""
            SELECT l FROM Load l
            WHERE (:everyLoad = TRUE OR (l.deliveredAt >= :from AND l.deliveredAt < :to))
            """)
    List<Load> findLoads(
            @Param("everyLoad") boolean everyLoad, @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    @Query("""
            SELECT DISTINCT i FROM Invoice i
            JOIN i.load l
            LEFT JOIN FETCH i.lineItems
            WHERE (:everyLoad = TRUE OR (l.deliveredAt >= :from AND l.deliveredAt < :to))
            """)
    List<Invoice> findInvoicesWithLines(
            @Param("everyLoad") boolean everyLoad, @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    @Query("""
            SELECT c FROM ShipmentCost c
            JOIN c.load l
            WHERE (:everyLoad = TRUE OR (l.deliveredAt >= :from AND l.deliveredAt < :to))
            """)
    List<ShipmentCost> findLoadCosts(
            @Param("everyLoad") boolean everyLoad, @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    @Query("""
            SELECT s FROM TripStop s
            JOIN FETCH s.trip t
            LEFT JOIN FETCH t.truck
            JOIN s.load l
            WHERE (:everyLoad = TRUE OR (l.deliveredAt >= :from AND l.deliveredAt < :to))
            """)
    List<TripStop> findStopsWithTrip(
            @Param("everyLoad") boolean everyLoad, @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Every load on the trips of the counted loads, also a load that is itself outside the period. */
    @Query("""
            SELECT DISTINCT new com.company.logicstic.repository.ProfitabilityReadRepository$TripLoad(
                s.trip.id, s.load.id)
            FROM TripStop s
            WHERE s.trip.id IN (
                SELECT counted.trip.id FROM TripStop counted
                JOIN counted.load l
                WHERE (:everyLoad = TRUE OR (l.deliveredAt >= :from AND l.deliveredAt < :to)))
            """)
    List<TripLoad> findLoadsOnTheirTrips(
            @Param("everyLoad") boolean everyLoad, @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Costs of the trips of the counted loads that nobody has split over the loads yet. */
    @Query("""
            SELECT c FROM ShipmentCost c
            WHERE c.load IS NULL
              AND c.trip.id IN (
                SELECT counted.trip.id FROM TripStop counted
                JOIN counted.load l
                WHERE (:everyLoad = TRUE OR (l.deliveredAt >= :from AND l.deliveredAt < :to)))
            """)
    List<ShipmentCost> findUnallocatedTripCosts(
            @Param("everyLoad") boolean everyLoad, @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);
}
