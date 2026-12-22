package com.company.logicstic.service.alert;

import com.company.logicstic.common.enums.NotificationEventType;
import com.company.logicstic.common.enums.NotificationSeverity;
import com.company.logicstic.service.system.NotificationWriter;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Turns operational conditions in one tenant database into notifications. Every alert has a
 * dedupe key, so scanning the same state again creates nothing.
 */
@Component
public class OperationalAlertScanner {

    private static final int MAX_ROWS = 500;
    private static final int MAX_REASON = 300;
    private static final DateTimeFormatter LOCAL_TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private static final Map<String, String> EXCEPTION_LABELS = Map.of(
            "DELAY", "Chậm trễ",
            "DAMAGE", "Hư hỏng hàng",
            "SHORTAGE", "Thiếu hàng",
            "OVERAGE", "Thừa hàng",
            "REFUSED", "Khách từ chối nhận",
            "ACCIDENT", "Tai nạn",
            "BREAKDOWN", "Xe hỏng",
            "WEATHER", "Thời tiết",
            "DOCUMENTATION", "Chứng từ",
            "OTHER", "Khác");

    /** Same conditions as the operational risk list (LoadOperationalReadService), minus drafts. */
    private static final String OPEN_LOADS = """
            SELECT l.id, l.number, l.name, c.name AS customer, l.assigned_dispatcher_id,
                   l.requested_pickup_date, l.requested_delivery_date
            FROM public.loads l
            LEFT JOIN public.customers c ON c.id = l.customer_id
            WHERE l.delivered_at IS NULL AND l.cancelled_at IS NULL
              AND l.status NOT IN ('DRAFT', 'DELIVERED', 'COMPLETED', 'CANCELLED')
            """;

    private final NotificationWriter notifications;
    private final OperationalAlertProperties properties;

    public OperationalAlertScanner(NotificationWriter notifications, OperationalAlertProperties properties) {
        this.notifications = notifications;
        this.properties = properties;
    }

    /** @return number of notifications created */
    public int scan(NamedParameterJdbcTemplate jdbc, Instant now) {
        return overdueDeliveries(jdbc, now)
                + overduePickups(jdbc, now)
                + openExceptions(jdbc, now)
                + draftInvoices(jdbc, now);
    }

    private int overdueDeliveries(NamedParameterJdbcTemplate jdbc, Instant now) {
        var loads = jdbc.query(OPEN_LOADS + """
                  AND l.requested_delivery_date < :now AND l.requested_delivery_date >= :since
                ORDER BY l.requested_delivery_date, l.id LIMIT :limit
                """, window(now), OperationalAlertScanner::load);
        int created = 0;
        for (LoadRow load : loads) {
            created += notify(
                    jdbc,
                    dispatchers(jdbc, load.dispatcherId(), null),
                    new Alert(
                            "Lô hàng quá hạn giao",
                            load.label() + ": hẹn giao " + local(load.delivery()) + ", chưa ghi nhận đã giao.",
                            "load-overdue:" + load.id() + ":" + load.delivery().getEpochSecond(),
                            NotificationSeverity.HIGH,
                            NotificationEventType.LOAD_OVERDUE));
        }
        return created;
    }

    /** A load not picked up on time is the recorded sign that its delivery is at risk. */
    private int overduePickups(NamedParameterJdbcTemplate jdbc, Instant now) {
        var loads = jdbc.query(OPEN_LOADS + """
                  AND l.picked_up_at IS NULL
                  AND l.requested_pickup_date < :now AND l.requested_pickup_date >= :since
                  AND (l.requested_delivery_date IS NULL OR l.requested_delivery_date >= :now)
                ORDER BY l.requested_pickup_date, l.id LIMIT :limit
                """, window(now), OperationalAlertScanner::load);
        int created = 0;
        for (LoadRow load : loads) {
            created += notify(
                    jdbc,
                    dispatchers(jdbc, load.dispatcherId(), null),
                    new Alert(
                            "Lô hàng có nguy cơ trễ giao",
                            load.label() + ": hẹn lấy hàng " + local(load.pickup()) + ", chưa ghi nhận đã lấy hàng.",
                            "load-risk:" + load.id() + ":" + load.pickup().getEpochSecond(),
                            NotificationSeverity.MEDIUM,
                            NotificationEventType.LOAD_DELIVERY_RISK));
        }
        return created;
    }

    private int openExceptions(NamedParameterJdbcTemplate jdbc, Instant now) {
        var exceptions = jdbc.query(
                """
                SELECT x.id AS exception_id, x."type", x.reason, x.reported_by_id, x.reported_by_name,
                       l.id, l.number, l.name, c.name AS customer, l.assigned_dispatcher_id,
                       l.requested_pickup_date, l.requested_delivery_date
                FROM public.load_exceptions x
                JOIN public.loads l ON l.id = x.load_id
                LEFT JOIN public.customers c ON c.id = l.customer_id
                WHERE x.resolved_at IS NULL AND x.created_at >= :since
                ORDER BY x.created_at, x.id LIMIT :limit
                """,
                window(now),
                (rs, row) -> new ExceptionRow(
                        rs.getObject("exception_id", UUID.class),
                        rs.getString("type"),
                        rs.getString("reason"),
                        rs.getObject("reported_by_id", UUID.class),
                        rs.getString("reported_by_name"),
                        load(rs, row)));
        int created = 0;
        for (ExceptionRow exception : exceptions) {
            boolean urgent = "ACCIDENT".equals(exception.type()) || "BREAKDOWN".equals(exception.type());
            created += notify(
                    jdbc,
                    dispatchers(jdbc, exception.load().dispatcherId(), exception.reporterId()),
                    new Alert(
                            "Sự cố lô hàng: " + EXCEPTION_LABELS.getOrDefault(exception.type(), exception.type()),
                            exception.load().label() + ": " + shorten(exception.reason()) + " (người báo: "
                                    + exception.reporterName() + ")",
                            "load-exception:" + exception.load().id() + ":" + exception.id(),
                            urgent ? NotificationSeverity.CRITICAL : NotificationSeverity.HIGH,
                            NotificationEventType.LOAD_EXCEPTION));
        }
        return created;
    }

    /** One reminder a day while old drafts exist, addressed to the people who can issue them. */
    private int draftInvoices(NamedParameterJdbcTemplate jdbc, Instant now) {
        ZonedDateTime local = now.atZone(properties.timeZone());
        if (local.getHour() < properties.draftInvoiceHour()) {
            return 0;
        }
        Integer drafts = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM public.invoices WHERE status = 'DRAFT' AND created_at < :before
                """, Map.of("before", timestamp(now.minus(properties.draftInvoiceAge()))), Integer.class);
        if (drafts == null || drafts == 0) {
            return 0;
        }
        return notify(
                jdbc,
                activeWithRole(jdbc, List.of("ADMIN", "ACCOUNTANT")),
                new Alert(
                        "Hóa đơn nháp chờ hoàn tất",
                        "Có " + drafts + " hóa đơn nháp chưa hoàn tất, tạo đã quá "
                                + properties.draftInvoiceAge().toHours() + " giờ.",
                        "invoice-draft:" + local.toLocalDate(),
                        NotificationSeverity.MEDIUM,
                        NotificationEventType.INVOICE_DRAFT_PENDING));
    }

    private int notify(NamedParameterJdbcTemplate jdbc, List<UUID> recipients, Alert alert) {
        int created = 0;
        for (UUID recipient : recipients) {
            if (notifications.create(
                    jdbc,
                    recipient,
                    alert.title(),
                    alert.message(),
                    alert.dedupeKey(),
                    alert.severity(),
                    alert.eventType())) {
                created++;
            }
        }
        return created;
    }

    /**
     * The load's own dispatcher, or every active admin and dispatcher when it has none who can act.
     *
     * @param reporterId person who already knows about the alert, may be null
     */
    private List<UUID> dispatchers(NamedParameterJdbcTemplate jdbc, UUID dispatcherId, UUID reporterId) {
        if (dispatcherId != null && !dispatcherId.equals(reporterId)) {
            Boolean active = jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM public.employees WHERE id = :id AND status = 'ACTIVE')
                    """, Map.of("id", dispatcherId), Boolean.class);
            if (Boolean.TRUE.equals(active)) {
                return List.of(dispatcherId);
            }
        }
        return activeWithRole(jdbc, List.of("ADMIN", "DISPATCHER")).stream()
                .filter(id -> !id.equals(reporterId))
                .toList();
    }

    private static List<UUID> activeWithRole(NamedParameterJdbcTemplate jdbc, List<String> roles) {
        return jdbc.queryForList("""
                SELECT e.id FROM public.employees e
                JOIN public.tenant_roles r ON r.id = e.role_id
                WHERE e.status = 'ACTIVE' AND UPPER(BTRIM(r.normalized_name)) IN (:roles)
                ORDER BY e.id
                """, Map.of("roles", roles), UUID.class);
    }

    private MapSqlParameterSource window(Instant now) {
        return new MapSqlParameterSource()
                .addValue("now", timestamp(now))
                .addValue("since", timestamp(now.minus(properties.lookback())))
                .addValue("limit", MAX_ROWS);
    }

    private String local(Instant instant) {
        return LOCAL_TIME.format(instant.atZone(properties.timeZone()));
    }

    private static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static String shorten(String reason) {
        return reason.length() <= MAX_REASON ? reason : reason.substring(0, MAX_REASON) + "…";
    }

    private static LoadRow load(ResultSet rs, int row) throws SQLException {
        return new LoadRow(
                rs.getObject("id", UUID.class),
                rs.getLong("number"),
                rs.getString("name"),
                rs.getString("customer"),
                rs.getObject("assigned_dispatcher_id", UUID.class),
                instant(rs, "requested_pickup_date"),
                instant(rs, "requested_delivery_date"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private record LoadRow(
            UUID id, long number, String name, String customer, UUID dispatcherId, Instant pickup, Instant delivery) {
        String label() {
            return "Lô " + number + " (" + name + (customer == null ? "" : ", khách " + customer) + ")";
        }
    }

    private record ExceptionRow(
            UUID id, String type, String reason, UUID reporterId, String reporterName, LoadRow load) {}

    private record Alert(
            String title,
            String message,
            String dedupeKey,
            NotificationSeverity severity,
            NotificationEventType eventType) {}
}
