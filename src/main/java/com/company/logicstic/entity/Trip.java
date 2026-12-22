package com.company.logicstic.entity;

import org.hibernate.generator.EventType;
import org.hibernate.annotations.Generated;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
    name = "trips",
    indexes = {
        @Index(name = "ix_trips_truck_id", columnList = "truck_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
public class Trip extends BaseAuditableEntity {

    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Version
    @Column(name = "version", nullable = false)
    // Null until persist: Spring Data treats a null @Version as new and calls persist(), not merge().
    private Long version;

    // Filled by the IDENTITY column; read back after insert so the create response carries it.
    @Generated(event = EventType.INSERT)
    @Column(name = "\"number\"", nullable = false, insertable = false, updatable = false, unique = true)
    private Long number;

    @Column(name = "\"name\"", nullable = false, columnDefinition = "text")
    private String name;

    @Column(name = "total_distance", nullable = false)
    private Double totalDistance;

    @Column(name = "dispatched_at")
    private OffsetDateTime dispatchedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @Column(name = "status", nullable = false, columnDefinition = "text")
    private String status;

    @Column(name = "planned_distance_miles", precision = 12, scale = 3)
    private BigDecimal plannedDistanceMiles;

    @Column(name = "actual_distance_miles", precision = 12, scale = 3)
    private BigDecimal actualDistanceMiles;

    @Column(name = "loaded_miles", precision = 12, scale = 3)
    private BigDecimal loadedMiles;

    @Column(name = "empty_miles", precision = 12, scale = 3)
    private BigDecimal emptyMiles;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "truck_id")
    private Truck truck;

    @OneToMany(mappedBy = "trip", cascade = {CascadeType.PERSIST, CascadeType.MERGE}, orphanRemoval = true)
    private List<TripStop> stops = new ArrayList<>();

    @OneToMany(mappedBy = "trip", cascade = {CascadeType.PERSIST, CascadeType.MERGE}, orphanRemoval = true)
    private List<TripDriverAssignment> driverAssignments = new ArrayList<>();
}
