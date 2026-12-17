package com.company.logicstic.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "notifications", schema = "public")
@Getter
@Setter
@NoArgsConstructor
public class Notification {

    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "title", nullable = false, columnDefinition = "text")
    private String title;

    @Column(name = "message", nullable = false, columnDefinition = "text")
    private String message;

    @Column(name = "is_read", nullable = false)
    private Boolean isRead;

    @Column(name = "created_date", nullable = false)
    private OffsetDateTime createdDate;

    /**
     * Recipient employee. {@code null} means a legacy tenant-wide broadcast that
     * is visible to every authenticated user in the tenant.
     */
    @Column(name = "recipient_employee_id")
    private UUID recipientEmployeeId;

    /** Stable idempotency key for generated notifications; nullable for ad-hoc rows. */
    @Column(name = "dedupe_key", columnDefinition = "text")
    private String dedupeKey;

    /** {@link com.company.logicstic.common.enums.NotificationSeverity} name. */
    @Column(name = "severity", nullable = false, columnDefinition = "text")
    private String severity = "INFO";

    /** {@link com.company.logicstic.common.enums.NotificationEventType} name. */
    @Column(name = "event_type", nullable = false, columnDefinition = "text")
    private String eventType = "GENERAL";
}
