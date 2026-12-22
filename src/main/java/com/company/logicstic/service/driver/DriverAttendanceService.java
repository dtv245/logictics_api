package com.company.logicstic.service.driver;

import com.company.logicstic.common.Texts;
import com.company.logicstic.dto.driverattendance.AttendanceShiftView;
import com.company.logicstic.dto.driverattendance.ManualShiftRequest;
import com.company.logicstic.dto.driverattendance.UpdateShiftRequest;
import com.company.logicstic.dto.driverattendance.VoidShiftRequest;
import com.company.logicstic.entity.AttendanceAdjustmentStatus;
import com.company.logicstic.entity.AttendanceAdjustmentType;
import com.company.logicstic.entity.AttendanceShiftSource;
import com.company.logicstic.entity.AttendanceShiftStatus;
import com.company.logicstic.entity.DriverAttendanceAdjustment;
import com.company.logicstic.entity.DriverAttendanceBreak;
import com.company.logicstic.entity.DriverAttendanceShift;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.DriverAttendanceMapper;
import com.company.logicstic.repository.DriverAttendanceAdjustmentRepository;
import com.company.logicstic.repository.DriverAttendanceBreakRepository;
import com.company.logicstic.repository.DriverAttendanceShiftRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TruckRepository;
import com.company.logicstic.service.system.CurrentUserService;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Attendance commands of the office: enter, correct or void a shift. Each one writes an audit row. */
@Service
@Transactional
public class DriverAttendanceService {
    private final DriverAttendanceShiftRepository shifts;
    private final DriverAttendanceBreakRepository breaks;
    private final DriverAttendanceAdjustmentRepository adjustments;
    private final EmployeeRepository employees;
    private final TruckRepository trucks;
    private final TripRepository trips;
    private final DriverAttendanceMapper mapper;
    private final CurrentUserService currentUserService;
    private final String defaultTimeZone;
    private final int standardShiftMinutes;
    private final Clock clock;

    public DriverAttendanceService(
            DriverAttendanceShiftRepository shifts,
            DriverAttendanceBreakRepository breaks,
            DriverAttendanceAdjustmentRepository adjustments,
            EmployeeRepository employees,
            TruckRepository trucks,
            TripRepository trips,
            DriverAttendanceMapper mapper,
            CurrentUserService currentUserService,
            @Value("${app.attendance.time-zone:Asia/Ho_Chi_Minh}") String defaultTimeZone,
            @Value("${app.attendance.standard-shift-minutes:480}") int standardShiftMinutes,
            Clock clock) {
        this.shifts = shifts;
        this.breaks = breaks;
        this.adjustments = adjustments;
        this.employees = employees;
        this.trucks = trucks;
        this.trips = trips;
        this.mapper = mapper;
        this.currentUserService = currentUserService;
        this.defaultTimeZone = defaultTimeZone;
        this.standardShiftMinutes =
                standardShiftMinutes > 0 ? standardShiftMinutes : DriverAttendanceMapper.DEFAULT_STANDARD_SHIFT_MINUTES;
        this.clock = clock;
    }

    public AttendanceShiftView createManualShift(UUID driverId, ManualShiftRequest request) {
        Employee driver = lockDriver(driverId);
        UUID actor = currentUserService.requireEmployeeId();
        validateTimeRange(request.checkInAt(), request.checkOutAt());
        int breakMinutes = Objects.requireNonNullElse(request.breakMinutes(), 0);
        validateBreakMinutes(breakMinutes);
        ZoneId zone = AttendanceRules.zone(request.timezone(), defaultTimeZone);
        ensureNoOverlap(driverId, request.checkInAt(), request.checkOutAt(), null);
        Truck truck = resolveTruck(request.truckId());
        Trip trip = resolveTrip(request.tripId());
        OffsetDateTime now = OffsetDateTime.now(clock);

        DriverAttendanceShift shift = new DriverAttendanceShift();
        shift.setEmployee(driver);
        shift.setWorkDate(request.checkInAt().atZoneSameInstant(zone).toLocalDate());
        shift.setStatus(AttendanceShiftStatus.COMPLETED);
        shift.setSource(AttendanceShiftSource.ADMIN_MANUAL);
        shift.setCheckInAt(request.checkInAt());
        shift.setCheckOutAt(request.checkOutAt());
        shift.setCheckInLocation(Texts.blankToNull(request.checkInLocation()));
        shift.setCheckOutLocation(Texts.blankToNull(request.checkOutLocation()));
        shift.setCheckOutNote(Texts.blankToNull(request.note()));
        shift.setTruck(truck);
        shift.setTrip(trip);
        shift.setStandardShiftMinutes(standardShiftMinutes);
        shift.setAdjusted(false);
        recalculate(shift, breakMinutes);
        DriverAttendanceShift saved = saveShiftCatchingActiveConflict(shift);

        DriverAttendanceAdjustment audit =
                audit(saved, driver, AttendanceAdjustmentType.MANUAL_SHIFT, request.reason(), actor, now);
        recordNewTimes(audit, saved);
        return mapper.toShiftView(saved, List.of(), List.of(adjustments.saveAndFlush(audit)), now);
    }

    public AttendanceShiftView updateShift(UUID driverId, UUID shiftId, UpdateShiftRequest request) {
        Employee driver = lockDriver(driverId);
        UUID actor = currentUserService.requireEmployeeId();
        DriverAttendanceShift shift = requireShift(driverId, shiftId);
        requireEditable(shift, request.expectedVersion());
        validateTimeRange(request.checkInAt(), request.checkOutAt());
        int breakMinutes = request.breakMinutes() != null
                ? request.breakMinutes()
                : Objects.requireNonNullElse(shift.getBreakMinutes(), 0);
        validateBreakMinutes(breakMinutes);
        ZoneId zone = AttendanceRules.zone(request.timezone(), defaultTimeZone);
        ensureNoOverlap(driverId, request.checkInAt(), request.checkOutAt(), shift.getId());
        Truck truck = resolveTruck(request.truckId());
        Trip trip = resolveTrip(request.tripId());
        OffsetDateTime now = OffsetDateTime.now(clock);

        DriverAttendanceAdjustment audit =
                audit(shift, driver, AttendanceAdjustmentType.EDIT_TIME, request.reason(), actor, now);
        recordPreviousTimes(audit, shift);
        shift.setCheckInAt(request.checkInAt());
        shift.setCheckOutAt(request.checkOutAt());
        shift.setWorkDate(request.checkInAt().atZoneSameInstant(zone).toLocalDate());
        shift.setCheckInLocation(Texts.blankToNull(request.checkInLocation()));
        shift.setCheckOutLocation(Texts.blankToNull(request.checkOutLocation()));
        shift.setCheckOutNote(Texts.blankToNull(request.note()));
        shift.setTruck(truck);
        shift.setTrip(trip);
        recalculate(shift, breakMinutes);
        shift.setAdjusted(true);
        DriverAttendanceShift saved = shifts.saveAndFlush(shift);

        recordNewTimes(audit, saved);
        return mapper.toShiftView(
                saved,
                breaks.findByShift_IdOrderByStartedAtAsc(saved.getId()),
                List.of(adjustments.saveAndFlush(audit)),
                now);
    }

    public AttendanceShiftView voidShift(UUID driverId, UUID shiftId, VoidShiftRequest request) {
        Employee driver = lockDriver(driverId);
        UUID actor = currentUserService.requireEmployeeId();
        DriverAttendanceShift shift = requireShift(driverId, shiftId);
        if (shift.getStatus() == AttendanceShiftStatus.VOIDED) {
            throw new ConflictException("ATTENDANCE_SHIFT_ALREADY_VOIDED", "The shift is already voided");
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<DriverAttendanceBreak> shiftBreaks = closeOpenBreaks(shift, now);
        DriverAttendanceAdjustment audit =
                audit(shift, driver, AttendanceAdjustmentType.VOID_SHIFT, request.reason(), actor, now);
        recordPreviousTimes(audit, shift);
        shift.setStatus(AttendanceShiftStatus.VOIDED);
        DriverAttendanceShift saved = shifts.saveAndFlush(shift);
        return mapper.toShiftView(saved, shiftBreaks, List.of(adjustments.saveAndFlush(audit)), now);
    }

    private static void requireEditable(DriverAttendanceShift shift, Long expectedVersion) {
        if (shift.getStatus() == AttendanceShiftStatus.VOIDED) {
            throw new ConflictException("ATTENDANCE_SHIFT_VOIDED", "A voided shift cannot be edited");
        }
        if (shift.getStatus() != AttendanceShiftStatus.COMPLETED) {
            throw new ConflictException(
                    "ATTENDANCE_SHIFT_NOT_COMPLETED", "Only completed shifts can be edited directly");
        }
        if (!Objects.equals(expectedVersion, shift.getVersion())) {
            throw new ConflictException(
                    "CONCURRENT_MODIFICATION_CONFLICT",
                    "The attendance shift was modified concurrently; reload and retry");
        }
    }

    private List<DriverAttendanceBreak> closeOpenBreaks(DriverAttendanceShift shift, OffsetDateTime now) {
        List<DriverAttendanceBreak> shiftBreaks = breaks.findByShift_IdOrderByStartedAtAsc(shift.getId());
        boolean openBreakClosed = false;
        for (DriverAttendanceBreak item : shiftBreaks) {
            if (item.getEndedAt() == null) {
                item.setEndedAt(now);
                item.setDurationMinutes(DriverAttendanceMapper.minutesBetween(item.getStartedAt(), now));
                openBreakClosed = true;
            }
        }
        if (openBreakClosed) {
            breaks.saveAll(shiftBreaks);
        }
        return shiftBreaks;
    }

    /** Office changes take effect at once, so the same person requests and approves them. */
    private static DriverAttendanceAdjustment audit(
            DriverAttendanceShift shift,
            Employee driver,
            AttendanceAdjustmentType type,
            String reason,
            UUID actor,
            OffsetDateTime now) {
        DriverAttendanceAdjustment audit = new DriverAttendanceAdjustment();
        audit.setShift(shift);
        audit.setEmployee(driver);
        audit.setRequestType(type);
        audit.setStatus(AttendanceAdjustmentStatus.APPROVED);
        audit.setReason(reason.trim());
        audit.setRequestedBy(actor);
        audit.setRequestedAt(now);
        audit.setReviewedBy(actor);
        audit.setReviewedAt(now);
        return audit;
    }

    private static void recordPreviousTimes(DriverAttendanceAdjustment audit, DriverAttendanceShift shift) {
        audit.setPreviousCheckInAt(shift.getCheckInAt());
        audit.setPreviousCheckOutAt(shift.getCheckOutAt());
        audit.setPreviousBreakMinutes(shift.getBreakMinutes());
    }

    private static void recordNewTimes(DriverAttendanceAdjustment audit, DriverAttendanceShift shift) {
        audit.setRequestedCheckInAt(shift.getCheckInAt());
        audit.setRequestedCheckOutAt(shift.getCheckOutAt());
        audit.setRequestedBreakMinutes(shift.getBreakMinutes());
    }

    private DriverAttendanceShift requireShift(UUID driverId, UUID shiftId) {
        return shifts.findByIdAndEmployee_Id(shiftId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Attendance shift not found: " + shiftId));
    }

    private void ensureNoOverlap(UUID driverId, OffsetDateTime start, OffsetDateTime end, UUID excludeShiftId) {
        if (!shifts.findOverlapping(driverId, start, end, excludeShiftId, AttendanceShiftStatus.VOIDED)
                .isEmpty()) {
            throw new ConflictException(
                    "ATTENDANCE_SHIFT_OVERLAP",
                    "The attendance time range overlaps with another shift for this driver");
        }
    }

    private void recalculate(DriverAttendanceShift shift, int breakMinutes) {
        int gross = DriverAttendanceMapper.minutesBetween(shift.getCheckInAt(), shift.getCheckOutAt());
        int effectiveBreak = Math.max(0, breakMinutes);
        int net = Math.max(0, gross - effectiveBreak);
        int standard = shift.getStandardShiftMinutes() == null ? standardShiftMinutes : shift.getStandardShiftMinutes();
        if (standard <= 0) {
            standard = standardShiftMinutes;
        }
        shift.setGrossMinutes(gross);
        shift.setBreakMinutes(effectiveBreak);
        shift.setNetWorkMinutes(net);
        shift.setRegularMinutes(Math.min(net, standard));
        shift.setOvertimeMinutes(Math.max(0, net - standard));
    }

    private DriverAttendanceShift saveShiftCatchingActiveConflict(DriverAttendanceShift shift) {
        try {
            return shifts.saveAndFlush(shift);
        } catch (DataIntegrityViolationException conflict) {
            throw new ConflictException(
                    "ATTENDANCE_SHIFT_ALREADY_OPEN", "The driver already has an open attendance shift");
        }
    }

    private Employee lockDriver(UUID id) {
        return AttendanceRules.driver(employees.findByIdForUpdate(id), id);
    }

    private Truck resolveTruck(UUID truckId) {
        if (truckId == null) {
            return null;
        }
        return trucks.findById(truckId).orElseThrow(() -> new ResourceNotFoundException("Truck not found: " + truckId));
    }

    private Trip resolveTrip(UUID tripId) {
        if (tripId == null) {
            return null;
        }
        return trips.findById(tripId).orElseThrow(() -> new ResourceNotFoundException("Trip not found: " + tripId));
    }

    private static void validateTimeRange(OffsetDateTime start, OffsetDateTime end) {
        if (start == null || end == null || end.isBefore(start)) {
            throw new BadRequestException(
                    "INVALID_ATTENDANCE_TIME_RANGE", "The attendance end time must be on or after the start time");
        }
    }

    private static void validateBreakMinutes(int breakMinutes) {
        if (breakMinutes < 0) {
            throw new BadRequestException("INVALID_ATTENDANCE_BREAK_MINUTES", "Break minutes cannot be negative");
        }
    }
}
