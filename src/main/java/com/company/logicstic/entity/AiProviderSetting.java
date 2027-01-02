package com.company.logicstic.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

/** A company's saved model and encrypted key for one AI provider; at most one row per company is active. */
@Entity
@Table(name = "ai_provider_settings")
@Getter
@Setter
@NoArgsConstructor
public class AiProviderSetting {

    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false, length = 100)
    private String tenantId;

    @Column(name = "provider", nullable = false, updatable = false, length = 20)
    private String provider;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "model", length = 100)
    private String model;

    @Column(name = "api_key_encrypted", columnDefinition = "TEXT")
    private String apiKeyEncrypted;

    @Column(name = "api_key_last4", length = 4)
    private String apiKeyLast4;

    @Column(name = "updated_by_id", nullable = false)
    private UUID updatedById;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
