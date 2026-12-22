package com.company.logicstic.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(
        name = "driver_attendance_adjustments",
        indexes = {
            @Index(name = "ix_driver_attendance_adjustments_status_requested", columnList = "status, requested_at"),
            @Index(name = "ix_driver_attendance_adjustments_shift", columnList = "shift_id, created_at"),
            @Index(
                    name = "ix_driver_attendance_adjustments_employee_requested",
                    columnList = "employee_id, requested_at")
        })
@Getter
@Setter
@NoArgsConstructor
public class DriverAttendanceAdjustment extends BaseAuditableEntity {

    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shift_id")
    private DriverAttendanceShift shift;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 20)
    private AttendanceAdjustmentType requestType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AttendanceAdjustmentStatus status = AttendanceAdjustmentStatus.PENDING;

    @Column(name = "previous_check_in_at")
    private OffsetDateTime previousCheckInAt;

    @Column(name = "previous_check_out_at")
    private OffsetDateTime previousCheckOutAt;

    @Column(name = "previous_break_minutes")
    private Integer previousBreakMinutes;

    @Column(name = "requested_check_in_at")
    private OffsetDateTime requestedCheckInAt;

    @Column(name = "requested_check_out_at")
    private OffsetDateTime requestedCheckOutAt;

    @Column(name = "requested_break_minutes")
    private Integer requestedBreakMinutes;

    @Column(name = "reason", nullable = false, columnDefinition = "text")
    private String reason;

    @Column(name = "requested_by")
    private UUID requestedBy;

    @Column(name = "requested_at", nullable = false)
    private OffsetDateTime requestedAt;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "review_note", columnDefinition = "text")
    private String reviewNote;
}
