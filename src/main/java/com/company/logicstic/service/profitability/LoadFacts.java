package com.company.logicstic.service.profitability;

import com.company.logicstic.entity.Invoice;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.ShipmentCost;
import com.company.logicstic.entity.Trip;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The stored rows that decide the profit of one load.
 *
 * @param trips the trips the load has a stop on, by id
 * @param loadsByTrip every load with a stop on each of those trips, this one included
 * @param unallocatedTripCosts costs of those trips that belong to no load
 */
record LoadFacts(
        Load load,
        List<Invoice> invoices,
        List<ShipmentCost> costs,
        Map<UUID, Trip> trips,
        Map<UUID, Set<UUID>> loadsByTrip,
        List<ShipmentCost> unallocatedTripCosts) {}
