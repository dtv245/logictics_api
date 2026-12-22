package com.company.logicstic.service.system;

import com.company.logicstic.common.enums.NotificationEventType;
import com.company.logicstic.common.enums.NotificationSeverity;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Single write path for generated notifications. It is stateless so the scheduled
 * scan can safely use the datasource of the tenant currently being processed.
 */
@Component
public class NotificationWriter {

    /**
     * Inserts a notification exactly once for the recipient/dedupe-key pair.
     *
     * @return {@code true} when a new row was created, {@code false} for a duplicate
     */
    public boolean create(
            NamedParameterJdbcTemplate jdbc, UUID recipientEmployeeId, String title, String message, String dedupeKey) {
        return create(
                jdbc,
                recipientEmployeeId,
                title,
                message,
                dedupeKey,
                NotificationSeverity.INFO,
                NotificationEventType.GENERAL);
    }

    /**
     * Inserts a classified notification exactly once for the recipient/dedupe-key pair.
     *
     * @return {@code true} when a new row was created, {@code false} for a duplicate
     */
    public boolean create(
            NamedParameterJdbcTemplate jdbc,
            UUID recipientEmployeeId,
            String title,
            String message,
            String dedupeKey,
            NotificationSeverity severity,
            NotificationEventType eventType) {
        if (recipientEmployeeId == null
                || !StringUtils.hasText(title)
                || !StringUtils.hasText(message)
                || !StringUtils.hasText(dedupeKey)
                || severity == null
                || eventType == null) {
            throw new IllegalArgumentException(
                    "Recipient, title, message, dedupe key, severity and event type are required");
        }
        var parameters = new MapSqlParameterSource()
                .addValue("id", UUID.randomUUID())
                .addValue("title", title)
                .addValue("message", message)
                .addValue("recipient", recipientEmployeeId)
                .addValue("dedupeKey", dedupeKey)
                .addValue("severity", severity.name())
                .addValue("eventType", eventType.name());
        int inserted = jdbc.update("""
                INSERT INTO public.notifications
                    (id, title, message, is_read, created_date, recipient_employee_id, dedupe_key,
                     severity, event_type)
                VALUES
                    (:id, :title, :message, false, now(), :recipient, :dedupeKey,
                     :severity, :eventType)
                ON CONFLICT (recipient_employee_id, dedupe_key) WHERE dedupe_key IS NOT NULL DO NOTHING
                """, parameters);
        return inserted > 0;
    }
}
