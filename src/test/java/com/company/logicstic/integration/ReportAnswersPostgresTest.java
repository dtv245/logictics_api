package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.company.logicstic.dto.profitability.LoadFinancialSummary;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The reports read many loads at once. Their totals must be the ones that come out when every load, or
 * every driver, is looked up alone.
 */
class ReportAnswersPostgresTest extends ReportDatabase {

    private static final String DELIVERED_IN_PERIOD = """
            (CAST(? AS date) IS NULL OR l.delivered_at >= CAST(? AS date)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh')
            AND (CAST(? AS date) IS NULL
                 OR l.delivered_at < (CAST(? AS date) + 1)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh')
            """;

    private record Totals(long loads, BigDecimal revenue, BigDecimal cost) {
        private Totals plus(Totals other) {
            return new Totals(loads + other.loads, revenue.add(other.revenue), cost.add(other.cost));
        }
    }

    @BeforeAll
    void fill() {
        growTo(1000);
    }

    @ParameterizedTest
    @CsvSource(
            nullValues = "-",
            value = {"-, -", "2026-03-01, 2026-03-31", "2026-11-01, -", "-, 2026-02-28", "2026-05-05, 2026-05-05"})
    @DisplayName("Lane and truck totals equal the sum of the single-load summaries")
    void profitabilityEqualsTheSumOfSingleLoads(LocalDate from, LocalDate to) {
        assertEquals(
                expected(from, to, """
                        COALESCE(NULLIF(UPPER(TRIM(l.origin_address_state)), ''), 'UNKNOWN') || ' > '
                            || UPPER(TRIM(l.destination_address_state))
                        """),
                totals(
                        profitability.getLaneProfitabilityReports(from, to),
                        lane -> lane.originState() + " > " + lane.destinationState() + " " + lane.currency(),
                        lane -> new Totals(lane.loadCount(), lane.totalRevenue(), lane.totalCost())));
        assertEquals(
                expected(from, to, """
                        COALESCE((SELECT MIN(t.truck_id::text) FROM trip_stops s JOIN trips t ON t.id = s.trip_id
                                  WHERE s.load_id = l.id HAVING COUNT(DISTINCT t.truck_id) = 1), 'none')
                        """),
                totals(
                        profitability.getTruckProfitabilityReports(from, to),
                        truck -> (truck.truckId() == null ? "none" : truck.truckId()) + " " + truck.currency(),
                        truck -> new Totals(truck.loadCount(), truck.totalRevenue(), truck.totalCost())));
    }

    @ParameterizedTest
    @CsvSource(
            nullValues = "-",
            value = {"-, -", "2026-03-01, 2026-03-31", "2026-11-01, -", "-, 2026-02-28", "2026-05-05, 2026-05-05"})
    @DisplayName("Each driver's figures equal a separate count of that driver's loads")
    void rankingEqualsOneCountPerDriver(LocalDate from, LocalDate to) {
        var drivers = ranking.getRanking(from, to, "VND", "score", 100).drivers();

        assertEquals(60, drivers.size());
        for (var driver : drivers) {
            Map<String, Object> row =
                    jdbc.queryForMap("""
                    SELECT count(*) AS loads,
                           count(*) FILTER (WHERE l.delivered_at <= l.requested_delivery_date) AS on_time,
                           COALESCE(SUM((SELECT count(*) FROM load_exceptions e WHERE e.load_id = l.id)), 0) AS exceptions
                    FROM loads l
                    JOIN trucks t ON t.id = l.assigned_truck_id
                    WHERE CAST(? AS uuid) IN (t.main_driver_id, t.secondary_driver_id)
                      AND l.delivered_at IS NOT NULL
                      AND """ + DELIVERED_IN_PERIOD, driver.driverId(), from, from, to, to);
            long loads = ((Number) row.get("loads")).longValue();
            assertEquals(loads, driver.completedLoads(), driver.driverName());
            assertEquals(((Number) row.get("exceptions")).intValue(), driver.exceptionsCount(), driver.driverName());
            if (loads > 0) {
                assertEquals(
                        ((Number) row.get("on_time")).doubleValue() * 100 / loads,
                        driver.onTimePercent().doubleValue(),
                        0.0501,
                        driver.driverName());
            }
        }
    }

    @ParameterizedTest
    @CsvSource(
            nullValues = "-",
            value = {"-, -, VND", "-, -, USD", "2026-03-01, 2026-03-31, VND", "2026-11-01, -, USD"})
    @DisplayName("A driver's revenue is the issued invoices in the report currency, less credit notes")
    void rankingRevenueCountsIssuedInvoicesInTheReportCurrency(LocalDate from, LocalDate to, String currency) {
        for (var driver : ranking.getRanking(from, to, currency, "score", 100).drivers()) {
            BigDecimal revenue = jdbc.queryForObject(
                    """
                    SELECT COALESCE(SUM(CASE WHEN i.invoice_purpose = 'CREDIT' THEN -i.subtotal_amount
                                             ELSE i.subtotal_amount END), 0)
                    FROM loads l
                    JOIN trucks t ON t.id = l.assigned_truck_id
                    JOIN invoices i ON i.load_id = l.id
                    WHERE i.status IN ('ISSUED', 'SENT', 'PARTIALLY_PAID', 'PAID')
                      AND i.subtotal_currency = ?
                      AND CAST(? AS uuid) IN (t.main_driver_id, t.secondary_driver_id)
                      AND l.delivered_at IS NOT NULL
                      AND """ + DELIVERED_IN_PERIOD, BigDecimal.class, currency, driver.driverId(), from, from, to, to);
            assertEquals(0, revenue.compareTo(driver.revenue()), driver.driverName());
        }
    }

    @Test
    @DisplayName("A driver without a delivered load has no on-time percentage and no score, and comes last")
    void driversWithoutLoadsAreNotScored() {
        var drivers = ranking.getRanking(null, null, "VND", "score", 100).drivers();
        var idle =
                drivers.stream().filter(driver -> driver.completedLoads() == 0).toList();

        assertFalse(idle.isEmpty());
        for (var driver : idle) {
            assertNull(driver.onTimePercent(), driver.driverName());
            assertNull(driver.score(), driver.driverName());
        }
        assertEquals(idle, drivers.subList(drivers.size() - idle.size(), drivers.size()));
    }

    /** The totals by group, from one summary for each load. */
    private Map<String, Totals> expected(LocalDate from, LocalDate to, String group) {
        Map<String, Totals> totals = new TreeMap<>();
        jdbc.query(
                "SELECT l.id, " + group + " AS report_group FROM loads l WHERE " + DELIVERED_IN_PERIOD,
                row -> {
                    LoadFinancialSummary load = profitability.getLoadFinancialSummary(row.getObject("id", UUID.class));
                    totals.merge(
                            row.getString("report_group") + " " + load.currency(),
                            new Totals(1, load.actualInvoicedRevenue(), load.actualCost()),
                            Totals::plus);
                },
                from,
                from,
                to,
                to);
        return totals;
    }

    private static <T> Map<String, Totals> totals(List<T> rows, Function<T, String> group, Function<T, Totals> totals) {
        Map<String, Totals> byGroup = new TreeMap<>();
        rows.forEach(row -> byGroup.put(group.apply(row), totals.apply(row)));
        return byGroup;
    }
}
