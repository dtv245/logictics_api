package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TripRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Every index by status or date must be one that PostgreSQL uses for a query the application sends. */
class ReportIndexPostgresTest extends ReportDatabase {

    private static final OffsetDateTime FROM = OffsetDateTime.parse("2026-03-01T00:00:00+07:00");
    private static final OffsetDateTime TO = OffsetDateTime.parse("2026-04-01T00:00:00+07:00");
    private static final Pageable NEWEST =
            PageRequest.of(0, 20, Sort.by("createdAt").descending());

    @Autowired
    private LoadRepository loads;

    @Autowired
    private TripRepository trips;

    @Autowired
    private InvoiceRepository invoices;

    @Autowired
    private PlatformTransactionManager transactions;

    @BeforeAll
    void fill() {
        growTo(10000);
    }

    private Stream<Arguments> uses() {
        LocalDate march = LocalDate.of(2026, 3, 1);
        return Stream.of(
                use("ix_loads_created_at", () -> loads.search(null, null, null, null, null, NEWEST)),
                use("ix_loads_status_created_at", () -> loads.search(null, "ASSIGNED", null, null, null, NEWEST)),
                use("ix_loads_delivered_at", () -> loads.findDeliveryTimes(FROM, TO)),
                use("ix_loads_delivered_at", () -> profitability.getLaneProfitabilityReports(march, march.plusDays(6))),
                use("ix_loads_delivered_at", () -> ranking.getRanking(march, march.plusDays(6), "VND", "score", 10)),
                use("ix_trips_created_at", () -> trips.search(null, null, null, null, NEWEST)),
                use("ix_trips_status_created_at", () -> trips.search(null, "ACTIVE", null, null, NEWEST)),
                use("ix_trips_completed_at", () -> trips.findCompletedBetween(FROM, TO)),
                use("ix_trips_dispatched_at", () -> trips.findActualMilesDispatchedBetween(FROM, TO)),
                use("ix_trips_dispatched_at", () -> trips.countDistinctTrucksDispatchedBetween(FROM, TO)),
                use("ix_invoices_created_at", () -> invoices.search(null, null, null, null, null, null, NEWEST)),
                use("ix_invoices_created_at", () -> invoices.findByPeriod(FROM, TO)),
                use("ix_invoices_created_at", () -> invoices.findByPeriodWithCustomer(FROM, TO)),
                use(
                        "ix_invoices_status_created_at",
                        () -> invoices.search("DRAFT", null, null, null, null, null, NEWEST)));
    }

    private static Arguments use(String index, Runnable query) {
        return Arguments.of(index, query);
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("uses")
    @DisplayName("The query scans the index that was added for it")
    void queryScansItsIndex(String index, Runnable query) {
        long before = scans(index);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            query.run();
            // Without this the counters of a session reach the statistics view up to a minute later.
            jdbc.queryForList("SELECT pg_stat_force_next_flush()");
        });
        assertTrue(scans(index) > before, () -> index + " was not used");
    }

    private long scans(String index) {
        return jdbc.queryForObject(
                "SELECT COALESCE(MAX(idx_scan), 0) FROM pg_stat_user_indexes WHERE indexrelname = ?",
                Long.class,
                index);
    }
}
