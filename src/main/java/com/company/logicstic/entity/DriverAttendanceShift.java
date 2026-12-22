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
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(
        name = "driver_attendance_shifts",
        indexes = {
            @Index(name = "ix_driver_attendance_shifts_employee_work_date", columnList = "employee_id, work_date"),
            @Index(name = "ix_driver_attendance_shifts_work_date_status", columnList = "work_date, status")
        })
@Getter
@Setter
@NoArgsConstructor
public class DriverAttendanceShift extends BaseAuditableEntity {

    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AttendanceShiftStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private AttendanceShiftSource source;

    @Column(name = "check_in_at", nullable = false)
    private OffsetDateTime checkInAt;

    @Column(name = "check_in_latitude", precision = 10, scale = 7)
    private BigDecimal checkInLatitude;

    @Column(name = "check_in_longitude", precision = 10, scale = 7)
    private BigDecimal checkInLongitude;

    @Column(name = "check_in_location", length = 255)
    private String checkInLocation;

    @Column(name = "check_in_note", length = 500)
    private String checkInNote;

    @Column(name = "check_out_at")
    private OffsetDateTime checkOutAt;

    @Column(name = "check_out_latitude", precision = 10, scale = 7)
    private BigDecimal checkOutLatitude;

    @Column(name = "check_out_longitude", precision = 10, scale = 7)
    private BigDecimal checkOutLongitude;

    @Column(name = "check_out_location", length = 255)
    private String checkOutLocation;

    @Column(name = "check_out_note", length = 500)
    private String checkOutNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "truck_id")
    private Truck truck;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id")
    private Trip trip;

    @Column(name = "gross_minutes", nullable = false)
    private Integer grossMinutes = 0;

    @Column(name = "break_minutes", nullable = false)
    private Integer breakMinutes = 0;

    @Column(name = "net_work_minutes", nullable = false)
    private Integer netWorkMinutes = 0;

    @Column(name = "regular_minutes", nullable = false)
    private Integer regularMinutes = 0;

    @Column(name = "overtime_minutes", nullable = false)
    private Integer overtimeMinutes = 0;

    @Column(name = "standard_shift_minutes", nullable = false)
    private Integer standardShiftMinutes = 480;

    @Column(name = "is_adjusted", nullable = false)
    private boolean isAdjusted = false;

    @Version
    @Column(name = "version", nullable = false)
    // Null until persist: Spring Data treats a null @Version as new and calls persist(), not merge().
    private Long version;
}
