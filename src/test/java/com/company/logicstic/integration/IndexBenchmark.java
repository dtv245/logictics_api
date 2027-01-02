package com.company.logicstic.integration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Runs EXPLAIN ANALYZE on the list and report queries without and with each index by status or date, also
 * the ones that were not worth adding. Started by hand; see docs/06-engineering/07-report-benchmark.md.
 */
class IndexBenchmark extends ReportDatabase {

    private static final Path OUTPUT = Path.of("target", "report-benchmark");
    private static final int RUNS = 9;

    private static final String LOADS = """
            SELECT * FROM loads l LEFT JOIN customers c ON c.id = l.customer_id
            LEFT JOIN trucks t ON t.id = l.assigned_truck_id LEFT JOIN employees d ON d.id = l.assigned_dispatcher_id
            """;
    private static final String TRIPS = "SELECT * FROM trips t LEFT JOIN trucks k ON k.id = t.truck_id\n";
    private static final String INVOICES = """
            SELECT * FROM invoices i LEFT JOIN loads l ON l.id = i.load_id
            LEFT JOIN customers c ON c.id = i.customer_id LEFT JOIN employees e ON e.id = i.employee_id
            """;
    private static final String MARCH = " >= '2026-03-01T00:00+07' AND %1$s < '2026-04-01T00:00+07'";

    private record Candidate(String index, String columns, String use, String query) {}

    private record Plan(double millis, long buffers, String text) {}

    private static final List<Candidate> CANDIDATES = List.of(
            new Candidate("ix_loads_created_at", "loads (created_at)", "Danh sách đơn", newest(LOADS, "l", null)),
            new Candidate(
                    "ix_loads_status_created_at",
                    "loads (status, created_at)",
                    "Danh sách đơn theo trạng thái",
                    newest(LOADS, "l", "ASSIGNED")),
            new Candidate(
                    "ix_loads_status_created_at",
                    "loads (status, created_at)",
                    "Đếm đơn theo trạng thái",
                    "SELECT count(*) FROM loads WHERE status = 'ASSIGNED'"),
            new Candidate(
                    "ix_loads_delivered_at",
                    "loads (delivered_at)",
                    "Giao đúng giờ, trễ, thời gian vận chuyển",
                    "SELECT l.picked_up_at, l.requested_delivery_date, l.delivered_at FROM loads l WHERE "
                            + march("l.delivered_at")),
            new Candidate("ix_trips_created_at", "trips (created_at)", "Danh sách chuyến", newest(TRIPS, "t", null)),
            new Candidate(
                    "ix_trips_status_created_at",
                    "trips (status, created_at)",
                    "Danh sách chuyến theo trạng thái",
                    newest(TRIPS, "t", "ACTIVE")),
            new Candidate(
                    "ix_trips_status_created_at",
                    "trips (status, created_at)",
                    "Đếm chuyến theo trạng thái",
                    "SELECT count(*) FROM trips WHERE status = 'ACTIVE'"),
            new Candidate(
                    "ix_trips_completed_at",
                    "trips (completed_at)",
                    "Số dặm trong tháng",
                    "SELECT * FROM trips t WHERE " + march("t.completed_at") + " AND t.cancelled_at IS NULL"),
            new Candidate(
                    "ix_trips_dispatched_at",
                    "trips (dispatched_at)",
                    "Số dặm để tính chi phí mỗi dặm",
                    "SELECT t.actual_distance_miles FROM trips t WHERE " + march("t.dispatched_at")),
            new Candidate(
                    "ix_invoices_created_at",
                    "invoices (created_at)",
                    "Danh sách hóa đơn",
                    newest(INVOICES, "i", null)),
            new Candidate(
                    "ix_invoices_created_at",
                    "invoices (created_at)",
                    "Doanh thu trong kỳ",
                    "SELECT * FROM invoices i WHERE " + march("i.created_at")),
            new Candidate(
                    "ix_invoices_status_created_at",
                    "invoices (status, created_at)",
                    "Danh sách hóa đơn theo trạng thái",
                    newest(INVOICES, "i", "DRAFT")),
            new Candidate(
                    "ix_invoices_status_created_at",
                    "invoices (status, created_at)",
                    "Đếm hóa đơn theo trạng thái",
                    "SELECT count(*) FROM invoices WHERE status = 'DRAFT'"),
            new Candidate(
                    "not_added_loads_requested_delivery_date",
                    "loads (requested_delivery_date)",
                    "Đơn có nguy cơ trễ (không thêm)",
                    """
                    SELECT count(*) FROM loads l WHERE l.cancelled_at IS NULL AND (
                        EXISTS (SELECT 1 FROM load_exceptions e WHERE e.load_id = l.id AND e.resolved_at IS NULL)
                        OR (l.picked_up_at IS NULL AND l.delivered_at IS NULL
                            AND l.requested_pickup_date < '2026-06-01T00:00+07')
                        OR (l.delivered_at IS NULL AND l.requested_delivery_date < '2026-06-01T00:00+07'))
                    """),
            new Candidate(
                    "not_added_invoices_upper_status",
                    "invoices (upper(status))",
                    "Tuổi nợ (không thêm)",
                    "SELECT * FROM invoices i LEFT JOIN customers c ON c.id = i.customer_id"
                            + " WHERE UPPER(i.status) IN ('ISSUED', 'SENT', 'PARTIALLY_PAID', 'PAID')"));

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private ObjectMapper json;

    @Test
    void measure() throws IOException {
        growTo(Integer.getInteger("benchmark.index-loads", 10000));
        StringBuilder table = new StringBuilder("""
                | Chỉ mục | Dùng cho | Trước (ms) | Sau (ms) | Trang đọc trước | Trang đọc sau |
                |---|---|---:|---:|---:|---:|
                """);
        StringBuilder plans = new StringBuilder();
        for (Candidate candidate : CANDIDATES) {
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                jdbc.execute("DROP INDEX IF EXISTS " + candidate.index());
                Plan before = explain(candidate.query());
                jdbc.execute("CREATE INDEX " + candidate.index() + " ON " + candidate.columns());
                Plan after = explain(candidate.query());
                status.setRollbackOnly();
                table.append(String.format(
                        Locale.ROOT,
                        "| `%s` | %s | %.2f | %.2f | %d | %d |%n",
                        candidate.columns(),
                        candidate.use(),
                        before.millis(),
                        after.millis(),
                        before.buffers(),
                        after.buffers()));
                plans.append(String.format(
                        "%s, %s%n%nBEFORE%n%s%n%nAFTER%n%s%n%n",
                        candidate.columns(), candidate.use(), before.text(), after.text()));
            });
        }
        Files.createDirectories(OUTPUT);
        Files.writeString(OUTPUT.resolve("indexes.md"), table);
        Files.writeString(OUTPUT.resolve("index-plans.txt"), plans);
    }

    /** The median time of several runs, and the pages and plan of the last one. */
    private Plan explain(String query) {
        List<Double> millis = new ArrayList<>();
        JsonNode plan = null;
        for (int run = 0; run < RUNS; run++) {
            plan = json.readTree(jdbc.queryForObject("EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON) " + query, String.class))
                    .get(0);
            millis.add(plan.get("Execution Time").asDouble());
        }
        millis.sort(null);
        JsonNode top = plan.get("Plan");
        return new Plan(
                millis.get(RUNS / 2),
                top.get("Shared Hit Blocks").asLong()
                        + top.get("Shared Read Blocks").asLong(),
                String.join("\n", jdbc.queryForList("EXPLAIN (ANALYZE, BUFFERS) " + query, String.class)));
    }

    private static String newest(String select, String alias, String status) {
        return select + (status == null ? "" : "WHERE " + alias + ".status = '" + status + "' ") + "ORDER BY " + alias
                + ".created_at DESC FETCH FIRST 20 ROWS ONLY";
    }

    private static String march(String column) {
        return column + String.format(MARCH, column);
    }
}
