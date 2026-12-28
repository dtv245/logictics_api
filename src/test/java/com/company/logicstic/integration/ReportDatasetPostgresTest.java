package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.dto.profitability.LaneProfitabilityReport;
import com.company.logicstic.dto.profitability.TruckProfitabilityReport;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The benchmark data is only useful while the three reports can read it and it covers their special cases. */
class ReportDatasetPostgresTest extends ReportDatabase {

    @BeforeAll
    void fill() {
        growTo(100);
        growTo(1000);
    }

    @Test
    void theSameTotalAlwaysGivesTheSameNumberOfRows() {
        Map<String, Integer> expected = Map.of(
                "loads", 1000,
                "trips", 895,
                "trip_stops", 1914,
                "trip_driver_assignments", 862,
                "invoices", 817,
                "invoice_line_items", 1534,
                "shipment_costs", 4067,
                "load_exceptions", 88);

        assertEquals(expected, expected.keySet().stream().collect(Collectors.toMap(Function.identity(), this::count)));
    }

    @Test
    void lanesCoverCompleteAndIncompleteGroupsInTwoCurrencies() {
        List<LaneProfitabilityReport> lanes = profitability.getLaneProfitabilityReports(null, null);

        assertEquals(
                1000,
                lanes.stream().mapToLong(LaneProfitabilityReport::loadCount).sum());
        assertEquals(
                List.of("USD", "VND"),
                lanes.stream()
                        .map(LaneProfitabilityReport::currency)
                        .distinct()
                        .sorted()
                        .toList());
        for (var availability : List.of(MetricAvailability.AVAILABLE, MetricAvailability.UNAVAILABLE)) {
            assertTrue(lanes.stream().anyMatch(lane -> lane.totalMilesMetric().availability() == availability));
            assertTrue(lanes.stream().anyMatch(lane -> lane.totalProfitMetric().availability() == availability));
        }
    }

    @Test
    void trucksCoverLoadsWithAndWithoutOneTruck() {
        List<TruckProfitabilityReport> trucks = profitability.getTruckProfitabilityReports(null, null);

        assertEquals(
                1000,
                trucks.stream().mapToLong(TruckProfitabilityReport::loadCount).sum());
        assertTrue(trucks.stream().anyMatch(truck -> truck.truckId() == null));
        assertTrue(trucks.stream().anyMatch(truck -> truck.truckId() != null));
    }

    @Test
    void rankingCoversDriversWithAndWithoutLoads() {
        var drivers = ranking.getRanking(null, null, "VND", "score", 100).drivers();

        assertEquals(60, drivers.size());
        assertTrue(drivers.stream().anyMatch(driver -> driver.completedLoads() > 0));
        assertTrue(drivers.stream().anyMatch(driver -> driver.completedLoads() == 0));
    }
}
