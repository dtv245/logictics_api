package com.company.logicstic.service.profitability;

import com.company.logicstic.common.BusinessPeriod;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.entity.ShipmentCost;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.repository.ProfitabilityReadRepository;
import com.company.logicstic.repository.ProfitabilityReadRepository.TripLoad;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Reads the facts of many loads at once, with the same few queries for ten loads or ten thousand. */
@Component
@RequiredArgsConstructor
class LoadFactsReader {

    private final ProfitabilityReadRepository repository;
    private final ZoneId appZoneId;

    /**
     * The loads delivered on the business days {@code from} to {@code to}, both included; a null end is
     * open. Without any end every load counts, delivered or not.
     */
    List<LoadFacts> read(LocalDate from, LocalDate to) {
        boolean every = from == null && to == null;
        BusinessPeriod period = BusinessPeriod.of(from, to, appZoneId);
        OffsetDateTime start = period.start();
        OffsetDateTime end = period.end();

        var loads = repository.findLoads(every, start, end);
        Map<UUID, List<Invoice>> invoices = repository.findInvoicesWithLines(every, start, end).stream()
                .collect(Collectors.groupingBy(invoice -> invoice.getLoad().getId()));
        Map<UUID, List<ShipmentCost>> costs = repository.findLoadCosts(every, start, end).stream()
                .collect(Collectors.groupingBy(cost -> cost.getLoad().getId()));
        Map<UUID, Map<UUID, Trip>> trips = new HashMap<>();
        for (TripStop stop : repository.findStopsWithTrip(every, start, end)) {
            trips.computeIfAbsent(stop.getLoad().getId(), load -> new LinkedHashMap<>())
                    .put(stop.getTrip().getId(), stop.getTrip());
        }
        Map<UUID, Set<UUID>> loadsByTrip = repository.findLoadsOnTheirTrips(every, start, end).stream()
                .collect(Collectors.groupingBy(
                        TripLoad::tripId, Collectors.mapping(TripLoad::loadId, Collectors.toSet())));
        Map<UUID, List<ShipmentCost>> tripCosts = repository.findUnallocatedTripCosts(every, start, end).stream()
                .collect(Collectors.groupingBy(cost -> cost.getTrip().getId()));

        return loads.stream()
                .map(load -> {
                    Map<UUID, Trip> ownTrips = trips.getOrDefault(load.getId(), Map.of());
                    return new LoadFacts(
                            load,
                            invoices.getOrDefault(load.getId(), List.of()),
                            costs.getOrDefault(load.getId(), List.of()),
                            ownTrips,
                            loadsByTrip,
                            ownTrips.keySet().stream()
                                    .flatMap(trip -> tripCosts.getOrDefault(trip, List.of()).stream())
                                    .toList());
                })
                .toList();
    }
}
