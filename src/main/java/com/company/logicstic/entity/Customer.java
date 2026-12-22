package com.company.logicstic.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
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
@Table(name = "customers")
@Getter
@Setter
@NoArgsConstructor
public class Customer extends BaseAuditableEntity {

    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "\"name\"", nullable = false, columnDefinition = "text")
    private String name;

    @Column(name = "email", columnDefinition = "text")
    private String email;

    @Column(name = "phone", columnDefinition = "text")
    private String phone;

    @Column(name = "status", nullable = false, columnDefinition = "text")
    private String status;

    @Column(name = "notes", columnDefinition = "text")
    private String notes;

    @Column(name = "tax_id", length = 50)
    private String taxId;

    @Column(name = "is_vat_exempt", nullable = false)
    private Boolean isVatExempt;

    /** Agreed payment term in days (0 = due on receipt); null when not agreed. */
    @Column(name = "payment_terms_days")
    private Integer paymentTermsDays;

    /** ISO 4217 currency used for quotes to this customer; null when not configured. */
    @Column(name = "default_currency", length = 3)
    private String defaultCurrency;

    @Column(name = "address_city", columnDefinition = "text")
    private String addressCity;

    @Column(name = "address_country", columnDefinition = "text")
    private String addressCountry;

    @Column(name = "address_line1", columnDefinition = "text")
    private String addressLine1;

    @Column(name = "address_line2", columnDefinition = "text")
    private String addressLine2;

    @Column(name = "address_state", columnDefinition = "text")
    private String addressState;

    @Column(name = "address_zip_code", columnDefinition = "text")
    private String addressZipCode;

    /** Short reference code used by operations (e.g. MINHPHAT); unique per tenant when set. */
    @Column(name = "code", length = 32)
    private String code;

    /** Person to contact at the customer for this account. */
    @Column(name = "contact_name", length = 200)
    private String contactName;

    @Column(name = "contact_phone", length = 50)
    private String contactPhone;
}
