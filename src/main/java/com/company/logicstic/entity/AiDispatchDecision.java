package com.company.logicstic.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
    name = "ai_dispatch_decisions",
    indexes = {
        @Index(name = "ix_ai_dispatch_decisions_session_id", columnList = "session_id"),
        @Index(name = "ix_ai_dispatch_decisions_status", columnList = "status")
    }
)
@Getter
@Setter
@NoArgsConstructor
public class AiDispatchDecision {

    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private AiDispatchSession session;

    @Column(name = "tenant_id", length = 100)
    private String tenantId;

    @Column(name = "\"type\"", nullable = false, columnDefinition = "text")
    private String type;

    @Column(name = "status", nullable = false, columnDefinition = "text")
    private String status;

    @Column(name = "reasoning", nullable = false, length = 4000)
    private String reasoning;

    @Column(name = "tool_name", length = 100)
    private String toolName;

    @Column(name = "tool_input", columnDefinition = "text")
    private String toolInput;

    @Column(name = "tool_output", columnDefinition = "text")
    private String toolOutput;

    @Column(name = "load_id")
    private UUID loadId;

    @Column(name = "truck_id")
    private UUID truckId;

    @Column(name = "trip_id")
    private UUID tripId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "executed_at")
    private OffsetDateTime executedAt;

    @Version
    @Column(name = "version", nullable = false)
    // Null until persist: Spring Data treats a null @Version as new and calls persist(), not merge().
    private Long version;

    @Column(name = "expires_at")
    private OffsetDateTime expiresAt;

    @Column(name = "approved_by_user_id")
    private UUID approvedByUserId;

    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    public void markFailed(String reason) {
        this.status = "Failed";
        this.rejectionReason = reason;
    }

    public void markExecuted(UUID userId, OffsetDateTime executedAt) {
        this.status = "Executed";
        this.approvedByUserId = userId;
        this.executedAt = executedAt;
    }

    public void markSuperseded(String reason) {
        this.status = "Superseded";
        this.rejectionReason = reason;
    }
}
