package com.company.logicstic.integration.lark.bot;

import com.company.logicstic.integration.lark.bot.LarkBotClient.Channel;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Delivery queue on top of the notifications table. Every method is one atomic statement. */
@Repository
@ConditionalOnProperty(prefix = "app.lark.bot", name = "enabled", havingValue = "true")
public class LarkNotificationDeliveryStore {

    private final NamedParameterJdbcTemplate jdbc;

    public LarkNotificationDeliveryStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Queues notifications created within {@code maxAge} that have not been looked at yet. */
    public int enqueueRecent(Duration maxAge) {
        return jdbc.update("""
                INSERT INTO public.lark_notification_deliveries (notification_id)
                SELECT n.id FROM public.notifications n
                WHERE n.created_date > now() - make_interval(secs => :maxAge)
                  AND NOT EXISTS (SELECT 1 FROM public.lark_notification_deliveries d
                                  WHERE d.notification_id = n.id)
                ON CONFLICT (notification_id) DO NOTHING
                """, Map.of("maxAge", maxAge.toSeconds()));
    }

    /**
     * Takes the next due delivery for {@code lease}. A crash after this call leaves the row
     * pending, so it is retried when the lease ends.
     */
    public Optional<LarkNotificationDelivery> claimNext(Duration lease) {
        return jdbc
                .query(
                        """
                WITH claimed AS (
                    UPDATE public.lark_notification_deliveries d
                    SET attempts = d.attempts + 1,
                        next_attempt_at = now() + make_interval(secs => :lease)
                    WHERE d.notification_id = (
                        SELECT due.notification_id FROM public.lark_notification_deliveries due
                        WHERE due.status = 'PENDING' AND due.next_attempt_at <= now()
                        ORDER BY due.next_attempt_at, due.notification_id
                        LIMIT 1
                        FOR UPDATE SKIP LOCKED)
                    RETURNING d.notification_id, d.attempts
                )
                SELECT c.notification_id, c.attempts, n.title, n.message, n.severity, n.event_type,
                       n.dedupe_key, n.recipient_employee_id,
                       NULLIF(BTRIM(CONCAT_WS(' ', e.first_name, e.last_name)), '') AS recipient_name,
                       CASE WHEN e.status IN ('ACTIVE', 'ON_LEAVE') THEN (
                           SELECT BTRIM(m.open_id) FROM public.lark_user_mappings m
                           WHERE m.employee_id = e.id AND BTRIM(m.open_id) <> ''
                           ORDER BY m.updated_at DESC NULLS LAST, m.id LIMIT 1) END AS open_id,
                       CASE WHEN e.status IN ('ACTIVE', 'ON_LEAVE') THEN NULLIF(BTRIM(e.email), '') END AS email
                FROM claimed c
                JOIN public.notifications n ON n.id = c.notification_id
                LEFT JOIN public.employees e ON e.id = n.recipient_employee_id
                """,
                        Map.of("lease", lease.toSeconds()),
                        (rs, row) -> new LarkNotificationDelivery(
                                rs.getObject("notification_id", UUID.class),
                                rs.getInt("attempts"),
                                rs.getString("title"),
                                rs.getString("message"),
                                rs.getString("severity"),
                                rs.getString("event_type"),
                                rs.getString("dedupe_key"),
                                rs.getObject("recipient_employee_id", UUID.class),
                                rs.getString("recipient_name"),
                                rs.getString("open_id"),
                                rs.getString("email")))
                .stream()
                .findFirst();
    }

    /** @return false when another recipient's copy of the same alert already went to the group */
    public boolean reserveGroupMessage(LarkNotificationDelivery delivery) {
        try {
            jdbc.update("""
                    UPDATE public.lark_notification_deliveries SET group_key = :key
                    WHERE notification_id = :id
                    """, Map.of("id", delivery.notificationId(), "key", delivery.alertKey()));
            return true;
        } catch (DuplicateKeyException taken) {
            return false;
        }
    }

    public void sent(UUID notificationId, Channel channel, String messageId) {
        jdbc.getJdbcTemplate().update("""
                UPDATE public.lark_notification_deliveries
                SET status = 'SENT', channel = ?, lark_message_id = ?, last_error = NULL, finished_at = now()
                WHERE notification_id = ?
                """, channel.name(), messageId, notificationId);
    }

    public void skipped(UUID notificationId, String reason) {
        finish(notificationId, "SKIPPED", reason);
    }

    public void failed(UUID notificationId, String error) {
        finish(notificationId, "FAILED", error);
    }

    public void retryLater(UUID notificationId, Duration delay, String error) {
        jdbc.update("""
                UPDATE public.lark_notification_deliveries
                SET next_attempt_at = now() + make_interval(secs => :delay), last_error = :error
                WHERE notification_id = :id
                """, Map.of("id", notificationId, "delay", delay.toSeconds(), "error", error));
    }

    private void finish(UUID notificationId, String status, String reason) {
        jdbc.update("""
                UPDATE public.lark_notification_deliveries
                SET status = :status, last_error = :reason, finished_at = now()
                WHERE notification_id = :id
                """, Map.of("id", notificationId, "status", status, "reason", reason));
    }
}
