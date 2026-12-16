package com.company.logicstic.service;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.driverattendance.ApproveAdjustmentRequest;
import com.company.logicstic.dto.driverattendance.AttendanceAdjustmentView;
import com.company.logicstic.dto.driverattendance.AttendanceShiftView;
import com.company.logicstic.dto.driverattendance.AttendanceSummaryView;
import com.company.logicstic.dto.driverattendance.CheckInRequest;
import com.company.logicstic.dto.driverattendance.CheckOutRequest;
import com.company.logicstic.dto.driverattendance.CreateAttendanceAdjustmentRequest;
import com.company.logicstic.dto.driverattendance.DriverAttendanceOverviewRowView;
import com.company.logicstic.dto.driverattendance.DriverAttendanceTimelineView;
import com.company.logicstic.dto.driverattendance.ManualShiftRequest;
import com.company.logicstic.dto.driverattendance.RejectAdjustmentRequest;
import com.company.logicstic.dto.driverattendance.StartBreakRequest;
import com.company.logicstic.dto.driverattendance.UpdateShiftRequest;
import com.company.logicstic.dto.driverattendance.VoidShiftRequest;
import com.company.logicstic.entity.AttendanceAdjustmentStatus;
import com.company.logicstic.entity.AttendanceAdjustmentType;
import com.company.logicstic.entity.AttendanceBreakType;
import com.company.logicstic.entity.AttendanceShiftSource;
import com.company.logicstic.entity.AttendanceShiftStatus;
import com.company.logicstic.entity.DriverAttendanceAdjustment;
import com.company.logicstic.entity.DriverAttendanceBreak;
import com.company.logicstic.entity.DriverAttendanceShift;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.exception.ForbiddenException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.DriverAttendanceMapper;
import com.company.logicstic.repository.DriverAttendanceAdjustmentRepository;
import com.company.logicstic.repository.DriverAttendanceBreakRepository;
import com.company.logicstic.repository.DriverAttendanceShiftRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TruckRepository;
import com.company.logicstic.dto.CurrentUserResponse;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional(readOnly = true)
public class DriverAttendanceService {

    private static final String DRIVER_ROLE = "DRIVER";
    private static final Set<AttendanceShiftStatus> ACTIVE_STATUSES =
            EnumSet.of(AttendanceShiftStatus.OPEN, AttendanceShiftStatus.ON_BREAK);
    private static final int MAX_RANGE_DAYS = 366;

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
            @Value("${app.attendance.standard-shift-minutes:480}") int standardShiftMinutes) {
        this.shifts = shifts;
        this.breaks = breaks;
        this.adjustments = adjustments;
        this.employees = employees;
        this.trucks = trucks;
        this.trips = trips;
        this.mapper = mapper;
        this.currentUserService = currentUserService;
        this.defaultTimeZone = defaultTimeZone;
        this.standardShiftMinutes = standardShiftMinutes > 0
                ? standardShiftMinutes : DriverAttendanceMapper.DEFAULT_STANDARD_SHIFT_MINUTES;
    }

    /** Overridable in tests to make time-dependent shift calculations deterministic. */
    OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    // ---------------------------------------------------------------------
    // Driver self-service
    // ---------------------------------------------------------------------

    public AttendanceShiftView getCurrentShift() {
        UUID driverId = requireDriverIdentity().employeeId();
        return findActiveShiftView(driverId, now());
    }

    @Transactional
    public AttendanceShiftView checkIn(CheckInRequest request) {
        CheckInRequest input = request == null
                ? new CheckInRequest(null, null, null, null, null, null, null) : request;
        UUID driverId = requireDriverIdentity().employeeId();
        validateLocation(input.latitude(), input.longitude());
        ZoneId zone = resolveZone(input.timezone());
        Employee driver = lockDriver(driverId);
        if (!shifts.findActiveForUpdate(driverId, ACTIVE_STATUSES).isEmpty()) {
            throw new ConflictException("ATTENDANCE_SHIFT_ALREADY_OPEN",
                    "The driver already has an open attendance shift");
        }
        OffsetDateTime now = now();
        DriverAttendanceShift shift = new DriverAttendanceShift();
        shift.setEmployee(driver);
        shift.setWorkDate(now.atZoneSameInstant(zone).toLocalDate());
        shift.setStatus(AttendanceShiftStatus.OPEN);
        shift.setSource(AttendanceShiftSource.DRIVER_SELF);
        shift.setCheckInAt(now);
        shift.setCheckInLatitude(input.latitude());
        shift.setCheckInLongitude(input.longitude());
        shift.setCheckInLocation(blankToNull(input.location()));
        shift.setCheckInNote(blankToNull(input.note()));
        shift.setTruck(resolveTruck(input.truckId()));
        shift.setTrip(resolveTrip(input.tripId()));
        shift.setStandardShiftMinutes(standardShiftMinutes);
        shift.setGrossMinutes(0);
        shift.setBreakMinutes(0);
        shift.setNetWorkMinutes(0);
        shift.setRegularMinutes(0);
        shift.setOvertimeMinutes(0);
        shift.setAdjusted(false);
        DriverAttendanceShift saved = saveShiftCatchingActiveConflict(shift);
        return mapper.toShiftView(saved, List.of(), List.of(), now);
    }

    @Transactional
    public AttendanceShiftView checkOut(CheckOutRequest request) {
        CheckOutRequest input = request == null
                ? new CheckOutRequest(null, null, null, null) : request;
        UUID driverId = requireDriverIdentity().employeeId();
        validateLocation(input.latitude(), input.longitude());
        lockDriver(driverId);
        DriverAttendanceShift shift = requireActiveShiftForUpdate(driverId);
        OffsetDateTime now = now();
        if (now.isBefore(shift.getCheckInAt())) {
            throw new BadRequestException("INVALID_ATTENDANCE_TIME_RANGE",
                    "Check-out time cannot be before check-in time");
        }
        List<DriverAttendanceBreak> shiftBreaks = loadBreaks(shift.getId());
        for (DriverAttendanceBreak item : shiftBreaks) {
            if (item.getEndedAt() == null) {
                item.setEndedAt(now);
                item.setDurationMinutes(DriverAttendanceMapper.minutesBetween(item.getStartedAt(), now));
            }
        }
        if (!shiftBreaks.isEmpty()) {
            breaks.saveAll(shiftBreaks);
        }
        int breakTotal = shiftBreaks.stream()
                .mapToInt(item -> item.getDurationMinutes() == null ? 0 : item.getDurationMinutes())
                .sum();
        shift.setStatus(AttendanceShiftStatus.COMPLETED);
        shift.setCheckOutAt(now);
        shift.setCheckOutLatitude(input.latitude());
        shift.setCheckOutLongitude(input.longitude());
        shift.setCheckOutLocation(blankToNull(input.location()));
        shift.setCheckOutNote(blankToNull(input.note()));
        recalculate(shift, breakTotal);
        DriverAttendanceShift saved = shifts.saveAndFlush(shift);
        return mapper.toShiftView(saved, shiftBreaks, loadShiftAdjustments(shift.getId()), now);
    }

    @Transactional
    public AttendanceShiftView startBreak(StartBreakRequest request) {
        UUID driverId = requireDriverIdentity().employeeId();
        validateLocation(request.latitude(), request.longitude());
        AttendanceBreakType breakType = parseBreakType(request.breakType());
        lockDriver(driverId);
        DriverAttendanceShift shift = requireActiveShiftForUpdate(driverId);
        List<DriverAttendanceBreak> shiftBreaks = new ArrayList<>(loadBreaks(shift.getId()));
        if (shift.getStatus() == AttendanceShiftStatus.ON_BREAK
                || shiftBreaks.stream().anyMatch(item -> item.getEndedAt() == null)) {
            throw new ConflictException("ATTENDANCE_BREAK_ALREADY_OPEN",
                    "The current shift already has an open break");
        }
        OffsetDateTime now = now();
        DriverAttendanceBreak item = new DriverAttendanceBreak();
        item.setShift(shift);
        item.setBreakType(breakType);
        item.setStartedAt(now);
        item.setLatitude(request.latitude());
        item.setLongitude(request.longitude());
        item.setNote(blankToNull(request.note()));
        try {
            breaks.saveAndFlush(item);
        } catch (DataIntegrityViolationException conflict) {
            throw new ConflictException("ATTENDANCE_BREAK_ALREADY_OPEN",
                    "The current shift already has an open break");
        }
        shiftBreaks.add(item);
        shift.setStatus(AttendanceShiftStatus.ON_BREAK);
        DriverAttendanceShift saved = shifts.saveAndFlush(shift);
        return mapper.toShiftView(saved, shiftBreaks, loadShiftAdjustments(shift.getId()), now);
    }

    @Transactional
    public AttendanceShiftView endBreak() {
        UUID driverId = requireDriverIdentity().employeeId();
        lockDriver(driverId);
        DriverAttendanceShift shift = requireActiveShiftForUpdate(driverId);
        List<DriverAttendanceBreak> shiftBreaks = loadBreaks(shift.getId());
        DriverAttendanceBreak open = shiftBreaks.stream()
                .filter(item -> item.getEndedAt() == null)
                .findFirst()
                .orElseThrow(() -> new ConflictException("ATTENDANCE_NO_ACTIVE_BREAK",
                        "There is no open break to end"));
        OffsetDateTime now = now();
        open.setEndedAt(now);
        open.setDurationMinutes(DriverAttendanceMapper.minutesBetween(open.getStartedAt(), now));
        breaks.saveAndFlush(open);
        int breakTotal = shiftBreaks.stream()
                .mapToInt(item -> item.getEndedAt() == null ? 0
                        : item.getDurationMinutes() == null ? 0 : item.getDurationMinutes())
                .sum();
        shift.setStatus(AttendanceShiftStatus.OPEN);
        shift.setBreakMinutes(breakTotal);
        DriverAttendanceShift saved = shifts.saveAndFlush(shift);
        return mapper.toShiftView(saved, shiftBreaks, loadShiftAdjustments(shift.getId()), now);
    }

    public DriverAttendanceTimelineView getMyTimeline(LocalDate from, LocalDate to, String timezone) {
        UUID driverId = requireDriverIdentity().employeeId();
        return buildTimeline(driverId, from, to, timezone);
    }

    @Transactional
    public AttendanceAdjustmentView submitMyAdjustment(CreateAttendanceAdjustmentRequest request) {
        UUID driverId = requireDriverIdentity().employeeId();
        Employee driver = lockDriver(driverId);
        AttendanceAdjustmentType type = parseAdjustmentType(request.requestType());
        OffsetDateTime now = now();
        DriverAttendanceAdjustment adjustment = new DriverAttendanceAdjustment();
        adjustment.setEmployee(driver);
        adjustment.setRequestType(type);
        adjustment.setStatus(AttendanceAdjustmentStatus.PENDING);
        adjustment.setReason(request.reason().trim());
        adjustment.setRequestedBy(driverId);
        adjustment.setRequestedAt(now);

        switch (type) {
            case EDIT_TIME -> {
                DriverAttendanceShift shift = requireEditableShift(driverId, request.shiftId());
                OffsetDateTime requestedIn = requireRequestedRange(request.requestedCheckInAt(),
                        request.requestedCheckOutAt());
                OffsetDateTime requestedOut = request.requestedCheckOutAt();
                int requestedBreak = request.requestedBreakMinutes() != null
                        ? request.requestedBreakMinutes()
                        : valueOrZero(shift.getBreakMinutes());
                validateBreakMinutes(requestedBreak);
                ensureNoOverlap(driverId, requestedIn, requestedOut, shift.getId());
                adjustment.setShift(shift);
                adjustment.setPreviousCheckInAt(shift.getCheckInAt());
                adjustment.setPreviousCheckOutAt(shift.getCheckOutAt());
                adjustment.setPreviousBreakMinutes(shift.getBreakMinutes());
                adjustment.setRequestedCheckInAt(requestedIn);
                adjustment.setRequestedCheckOutAt(requestedOut);
                adjustment.setRequestedBreakMinutes(requestedBreak);
            }
            case MANUAL_SHIFT -> {
                OffsetDateTime requestedIn = requireRequestedRange(request.requestedCheckInAt(),
                        request.requestedCheckOutAt());
                OffsetDateTime requestedOut = request.requestedCheckOutAt();
                int requestedBreak = request.requestedBreakMinutes() == null
                        ? 0 : request.requestedBreakMinutes();
                validateBreakMinutes(requestedBreak);
                ensureNoOverlap(driverId, requestedIn, requestedOut, null);
                adjustment.setRequestedCheckInAt(requestedIn);
                adjustment.setRequestedCheckOutAt(requestedOut);
                adjustment.setRequestedBreakMinutes(requestedBreak);
            }
            case VOID_SHIFT -> {
                DriverAttendanceShift shift = requireShiftForVoid(driverId, request.shiftId());
                adjustment.setShift(shift);
                adjustment.setPreviousCheckInAt(shift.getCheckInAt());
                adjustment.setPreviousCheckOutAt(shift.getCheckOutAt());
                adjustment.setPreviousBreakMinutes(shift.getBreakMinutes());
            }
        }
        return mapper.toAdjustmentView(adjustments.saveAndFlush(adjustment));
    }

    public PagedResponse<AttendanceAdjustmentView> listMyAdjustments(int page, int pageSize) {
        UUID driverId = requireDriverIdentity().employeeId();
        Pageable pageable = PaginationValidator.pageRequest(page, pageSize,
                Sort.by(Sort.Direction.DESC, "requestedAt"));
        return PagedResponse.from(adjustments.findByEmployee_Id(driverId, pageable)
                .map(mapper::toAdjustmentView));
    }

    // ---------------------------------------------------------------------
    // Admin / dispatcher / payroll read + admin/dispatcher write
    // ---------------------------------------------------------------------

    public DriverAttendanceTimelineView getTimeline(UUID driverId, LocalDate from, LocalDate to, String timezone) {
        requireDriver(driverId);
        return buildTimeline(driverId, from, to, timezone);
    }

    public AttendanceSummaryView getSummary(UUID driverId, LocalDate from, LocalDate to, String timezone) {
        requireDriver(driverId);
        return buildTimeline(driverId, from, to, timezone).summary();
    }

    @Transactional
    public AttendanceShiftView createManualShift(UUID driverId, ManualShiftRequest request) {
        Employee driver = lockDriver(driverId);
        UUID actor = currentActorId();
        validateTimeRange(request.checkInAt(), request.checkOutAt());
        int breakMinutes = request.breakMinutes() == null ? 0 : request.breakMinutes();
        validateBreakMinutes(breakMinutes);
        ZoneId zone = resolveZone(request.timezone());
        ensureNoOverlap(driverId, request.checkInAt(), request.checkOutAt(), null);
        Truck truck = resolveTruck(request.truckId());
        Trip trip = resolveTrip(request.tripId());
        OffsetDateTime now = now();

        DriverAttendanceShift shift = new DriverAttendanceShift();
        shift.setEmployee(driver);
        shift.setWorkDate(request.checkInAt().atZoneSameInstant(zone).toLocalDate());
        shift.setStatus(AttendanceShiftStatus.COMPLETED);
        shift.setSource(AttendanceShiftSource.ADMIN_MANUAL);
        shift.setCheckInAt(request.checkInAt());
        shift.setCheckOutAt(request.checkOutAt());
        shift.setCheckInLocation(blankToNull(request.checkInLocation()));
        shift.setCheckOutLocation(blankToNull(request.checkOutLocation()));
        shift.setCheckOutNote(blankToNull(request.note()));
        shift.setTruck(truck);
        shift.setTrip(trip);
        shift.setStandardShiftMinutes(standardShiftMinutes);
        shift.setAdjusted(false);
        recalculate(shift, breakMinutes);
        DriverAttendanceShift saved = saveShiftCatchingActiveConflict(shift);

        DriverAttendanceAdjustment audit = new DriverAttendanceAdjustment();
        audit.setShift(saved);
        audit.setEmployee(driver);
        audit.setRequestType(AttendanceAdjustmentType.MANUAL_SHIFT);
        audit.setStatus(AttendanceAdjustmentStatus.APPROVED);
        audit.setRequestedCheckInAt(saved.getCheckInAt());
        audit.setRequestedCheckOutAt(saved.getCheckOutAt());
        audit.setRequestedBreakMinutes(saved.getBreakMinutes());
        audit.setReason(request.reason().trim());
        audit.setRequestedBy(actor);
        audit.setRequestedAt(now);
        audit.setReviewedBy(actor);
        audit.setReviewedAt(now);
        DriverAttendanceAdjustment savedAudit = adjustments.saveAndFlush(audit);
        return mapper.toShiftView(saved, List.of(), List.of(savedAudit), now);
    }

    @Transactional
    public AttendanceShiftView updateShift(UUID driverId, UUID shiftId, UpdateShiftRequest request) {
        Employee driver = lockDriver(driverId);
        UUID actor = currentActorId();
        DriverAttendanceShift shift = requireShift(driverId, shiftId);
        if (shift.getStatus() == AttendanceShiftStatus.VOIDED) {
            throw new ConflictException("ATTENDANCE_SHIFT_VOIDED", "A voided shift cannot be edited");
        }
        if (shift.getStatus() != AttendanceShiftStatus.COMPLETED) {
            throw new ConflictException("ATTENDANCE_SHIFT_NOT_COMPLETED",
                    "Only completed shifts can be edited directly");
        }
        if (!Objects.equals(request.expectedVersion(), shift.getVersion())) {
            throw new ConflictException("CONCURRENT_MODIFICATION_CONFLICT",
                    "The attendance shift was modified concurrently; reload and retry");
        }
        validateTimeRange(request.checkInAt(), request.checkOutAt());
        int breakMinutes = request.breakMinutes() != null
                ? request.breakMinutes() : valueOrZero(shift.getBreakMinutes());
        validateBreakMinutes(breakMinutes);
        ZoneId zone = resolveZone(request.timezone());
        ensureNoOverlap(driverId, request.checkInAt(), request.checkOutAt(), shift.getId());
        Truck truck = resolveTruck(request.truckId());
        Trip trip = resolveTrip(request.tripId());

        OffsetDateTime previousIn = shift.getCheckInAt();
        OffsetDateTime previousOut = shift.getCheckOutAt();
        Integer previousBreak = shift.getBreakMinutes();
        shift.setCheckInAt(request.checkInAt());
        shift.setCheckOutAt(request.checkOutAt());
        shift.setWorkDate(request.checkInAt().atZoneSameInstant(zone).toLocalDate());
        shift.setCheckInLocation(blankToNull(request.checkInLocation()));
        shift.setCheckOutLocation(blankToNull(request.checkOutLocation()));
        shift.setCheckOutNote(blankToNull(request.note()));
        shift.setTruck(truck);
        shift.setTrip(trip);
        recalculate(shift, breakMinutes);
        shift.setAdjusted(true);
        DriverAttendanceShift saved = shifts.saveAndFlush(shift);

        OffsetDateTime now = now();
        DriverAttendanceAdjustment audit = new DriverAttendanceAdjustment();
        audit.setShift(saved);
        audit.setEmployee(driver);
        audit.setRequestType(AttendanceAdjustmentType.EDIT_TIME);
        audit.setStatus(AttendanceAdjustmentStatus.APPROVED);
        audit.setPreviousCheckInAt(previousIn);
        audit.setPreviousCheckOutAt(previousOut);
        audit.setPreviousBreakMinutes(previousBreak);
        audit.setRequestedCheckInAt(saved.getCheckInAt());
        audit.setRequestedCheckOutAt(saved.getCheckOutAt());
        audit.setRequestedBreakMinutes(saved.getBreakMinutes());
        audit.setReason(request.reason().trim());
        audit.setRequestedBy(actor);
        audit.setRequestedAt(now);
        audit.setReviewedBy(actor);
        audit.setReviewedAt(now);
        DriverAttendanceAdjustment savedAudit = adjustments.saveAndFlush(audit);
        return mapper.toShiftView(saved, loadBreaks(saved.getId()), List.of(savedAudit), now);
    }

    @Transactional
    public AttendanceShiftView voidShift(UUID driverId, UUID shiftId, VoidShiftRequest request) {
        Employee driver = lockDriver(driverId);
        UUID actor = currentActorId();
        DriverAttendanceShift shift = requireShift(driverId, shiftId);
        if (shift.getStatus() == AttendanceShiftStatus.VOIDED) {
            throw new ConflictException("ATTENDANCE_SHIFT_ALREADY_VOIDED", "The shift is already voided");
        }
        OffsetDateTime now = now();
        List<DriverAttendanceBreak> shiftBreaks = loadBreaks(shift.getId());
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
        OffsetDateTime previousIn = shift.getCheckInAt();
        OffsetDateTime previousOut = shift.getCheckOutAt();
        Integer previousBreak = shift.getBreakMinutes();
        shift.setStatus(AttendanceShiftStatus.VOIDED);
        DriverAttendanceShift saved = shifts.saveAndFlush(shift);

        DriverAttendanceAdjustment audit = new DriverAttendanceAdjustment();
        audit.setShift(saved);
        audit.setEmployee(driver);
        audit.setRequestType(AttendanceAdjustmentType.VOID_SHIFT);
        audit.setStatus(AttendanceAdjustmentStatus.APPROVED);
        audit.setPreviousCheckInAt(previousIn);
        audit.setPreviousCheckOutAt(previousOut);
        audit.setPreviousBreakMinutes(previousBreak);
        audit.setReason(request.reason().trim());
        audit.setRequestedBy(actor);
        audit.setRequestedAt(now);
        audit.setReviewedBy(actor);
        audit.setReviewedAt(now);
        DriverAttendanceAdjustment savedAudit = adjustments.saveAndFlush(audit);
        return mapper.toShiftView(saved, shiftBreaks, List.of(savedAudit), now);
    }

    public PagedResponse<DriverAttendanceOverviewRowView> getOverview(LocalDate from, LocalDate to,
            UUID driverId, String status, int page, int pageSize, String timezone) {
        ZoneId zone = resolveZone(timezone);
        DateRange range = resolveRange(from, to, zone);
        AttendanceShiftStatus statusFilter = parseOptionalShiftStatus(status);

        List<Employee> drivers;
        if (driverId != null) {
            drivers = List.of(requireDriver(driverId));
        } else {
            drivers = new ArrayList<>(employees.findAllByEmployeeType(EmployeeType.DRIVER));
        }
        drivers.sort(Comparator
                .comparing((Employee e) -> DriverAttendanceMapper.fullName(e) == null
                        ? "" : DriverAttendanceMapper.fullName(e), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Employee::getId));
        int currentPage = PaginationValidator.validatePage(page);
        int effectivePageSize = PaginationValidator.validatePageSize(pageSize);
        if (drivers.isEmpty()) {
            return new PagedResponse<>(List.of(), 0, 0, currentPage, effectivePageSize, false);
        }

        List<UUID> driverIds = drivers.stream().map(Employee::getId).toList();
        Map<UUID, List<DriverAttendanceShift>> shiftsByDriver = new HashMap<>();
        for (DriverAttendanceShift shift : shifts.findByEmployeeIdsAndWorkDateBetween(
                driverIds, range.from, range.to, AttendanceShiftStatus.VOIDED)) {
            if (statusFilter != null && shift.getStatus() != statusFilter) continue;
            shiftsByDriver.computeIfAbsent(shift.getEmployee().getId(), key -> new ArrayList<>()).add(shift);
        }
        Map<UUID, DriverAttendanceShift> activeByDriver = new HashMap<>();
        for (DriverAttendanceShift shift : shifts.findActiveByEmployeeIds(driverIds, ACTIVE_STATUSES)) {
            activeByDriver.putIfAbsent(shift.getEmployee().getId(), shift);
        }
        Map<UUID, Long> pendingByDriver = new HashMap<>();
        for (Object[] row : adjustments.countByEmployeeIdsAndStatus(driverIds, AttendanceAdjustmentStatus.PENDING)) {
            pendingByDriver.put((UUID) row[0], ((Number) row[1]).longValue());
        }

        List<DriverAttendanceOverviewRowView> rows = new ArrayList<>();
        for (Employee driver : drivers) {
            List<DriverAttendanceShift> driverShifts = shiftsByDriver.getOrDefault(driver.getId(), List.of());
            if (statusFilter != null && driverShifts.isEmpty()) continue;
            int totalShifts = driverShifts.size();
            int completedShifts = (int) driverShifts.stream()
                    .filter(s -> s.getStatus() == AttendanceShiftStatus.COMPLETED).count();
            int activeShifts = (int) driverShifts.stream()
                    .filter(s -> s.getStatus() == AttendanceShiftStatus.OPEN
                            || s.getStatus() == AttendanceShiftStatus.ON_BREAK).count();
            long gross = driverShifts.stream().mapToLong(s -> valueOrZero(s.getGrossMinutes())).sum();
            long breakTotal = driverShifts.stream().mapToLong(s -> valueOrZero(s.getBreakMinutes())).sum();
            long net = driverShifts.stream().mapToLong(s -> valueOrZero(s.getNetWorkMinutes())).sum();
            long regular = driverShifts.stream().mapToLong(s -> valueOrZero(s.getRegularMinutes())).sum();
            long overtime = driverShifts.stream().mapToLong(s -> valueOrZero(s.getOvertimeMinutes())).sum();
            DriverAttendanceShift active = activeByDriver.get(driver.getId());
            rows.add(new DriverAttendanceOverviewRowView(
                    driver.getId(),
                    DriverAttendanceMapper.fullName(driver),
                    totalShifts,
                    completedShifts,
                    activeShifts,
                    gross,
                    breakTotal,
                    net,
                    regular,
                    overtime,
                    active == null || active.getStatus() == null ? null : active.getStatus().name(),
                    active == null ? null : active.getCheckInAt(),
                    pendingByDriver.getOrDefault(driver.getId(), 0L)));
        }

        int totalItems = rows.size();
        int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / effectivePageSize);
        int fromIndex = Math.min((currentPage - 1) * effectivePageSize, totalItems);
        int toIndex = Math.min(fromIndex + effectivePageSize, totalItems);
        List<DriverAttendanceOverviewRowView> content = rows.subList(fromIndex, toIndex);
        return new PagedResponse<>(content, totalItems, totalPages, currentPage, effectivePageSize,
                toIndex < totalItems);
    }

    public PagedResponse<AttendanceAdjustmentView> listAdjustments(String status, UUID driverId,
            int page, int pageSize) {
        AttendanceAdjustmentStatus statusFilter = parseOptionalAdjustmentStatus(status);
        Pageable pageable = PaginationValidator.pageRequest(page, pageSize,
                Sort.by(Sort.Direction.DESC, "requestedAt"));
        Page<DriverAttendanceAdjustment> result = adjustments.search(statusFilter, driverId, pageable);
        return PagedResponse.from(result.map(mapper::toAdjustmentView));
    }

    @Transactional
    public AttendanceAdjustmentView approveAdjustment(UUID adjustmentId, ApproveAdjustmentRequest request) {
        UUID actor = currentActorId();
        DriverAttendanceAdjustment adjustment = adjustments.findByIdForUpdate(adjustmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Attendance adjustment not found: " + adjustmentId));
        if (adjustment.getStatus() != AttendanceAdjustmentStatus.PENDING) {
            throw new ConflictException("ATTENDANCE_ADJUSTMENT_ALREADY_REVIEWED",
                    "The attendance adjustment has already been reviewed");
        }
        UUID driverId = adjustment.getEmployee().getId();
        Employee driver = lockDriver(driverId);
        OffsetDateTime now = now();

        switch (adjustment.getRequestType()) {
            case EDIT_TIME -> {
                DriverAttendanceShift shift = adjustment.getShift();
                if (shift == null) {
                    throw new ResourceNotFoundException("Attendance shift not found for adjustment: " + adjustmentId);
                }
                if (shift.getStatus() == AttendanceShiftStatus.VOIDED) {
                    throw new ConflictException("ATTENDANCE_SHIFT_VOIDED", "A voided shift cannot be edited");
                }
                if (shift.getStatus() != AttendanceShiftStatus.COMPLETED) {
                    throw new ConflictException("ATTENDANCE_SHIFT_NOT_COMPLETED",
                            "Only completed shifts can be corrected");
                }
                OffsetDateTime requestedIn = requireRequestedRange(adjustment.getRequestedCheckInAt(),
                        adjustment.getRequestedCheckOutAt());
                OffsetDateTime requestedOut = adjustment.getRequestedCheckOutAt();
                ensureNoOverlap(driverId, requestedIn, requestedOut, shift.getId());
                int requestedBreak = adjustment.getRequestedBreakMinutes() != null
                        ? adjustment.getRequestedBreakMinutes() : valueOrZero(shift.getBreakMinutes());
                validateBreakMinutes(requestedBreak);
                ZoneId zone = resolveZone(null);
                shift.setCheckInAt(requestedIn);
                shift.setCheckOutAt(requestedOut);
                shift.setWorkDate(requestedIn.atZoneSameInstant(zone).toLocalDate());
                recalculate(shift, requestedBreak);
                shift.setAdjusted(true);
                shifts.saveAndFlush(shift);
            }
            case MANUAL_SHIFT -> {
                OffsetDateTime requestedIn = requireRequestedRange(adjustment.getRequestedCheckInAt(),
                        adjustment.getRequestedCheckOutAt());
                OffsetDateTime requestedOut = adjustment.getRequestedCheckOutAt();
                int requestedBreak = adjustment.getRequestedBreakMinutes() == null
                        ? 0 : adjustment.getRequestedBreakMinutes();
                validateBreakMinutes(requestedBreak);
                ensureNoOverlap(driverId, requestedIn, requestedOut, null);
                ZoneId zone = resolveZone(null);
                DriverAttendanceShift shift = new DriverAttendanceShift();
                shift.setEmployee(driver);
                shift.setWorkDate(requestedIn.atZoneSameInstant(zone).toLocalDate());
                shift.setStatus(AttendanceShiftStatus.COMPLETED);
                shift.setSource(AttendanceShiftSource.ADMIN_MANUAL);
                shift.setCheckInAt(requestedIn);
                shift.setCheckOutAt(requestedOut);
                shift.setStandardShiftMinutes(standardShiftMinutes);
                shift.setAdjusted(true);
                recalculate(shift, requestedBreak);
                DriverAttendanceShift saved = saveShiftCatchingActiveConflict(shift);
                adjustment.setShift(saved);
            }
            case VOID_SHIFT -> {
                DriverAttendanceShift shift = adjustment.getShift();
                if (shift == null) {
                    throw new ResourceNotFoundException("Attendance shift not found for adjustment: " + adjustmentId);
                }
                if (shift.getStatus() == AttendanceShiftStatus.VOIDED) {
                    throw new ConflictException("ATTENDANCE_SHIFT_ALREADY_VOIDED", "The shift is already voided");
                }
                List<DriverAttendanceBreak> shiftBreaks = loadBreaks(shift.getId());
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
                shift.setStatus(AttendanceShiftStatus.VOIDED);
                shifts.saveAndFlush(shift);
            }
        }

        adjustment.setStatus(AttendanceAdjustmentStatus.APPROVED);
        adjustment.setReviewedBy(actor);
        adjustment.setReviewedAt(now);
        adjustment.setReviewNote(blankToNull(request == null ? null : request.reviewNote()));
        DriverAttendanceAdjustment saved = adjustments.saveAndFlush(adjustment);
        return mapper.toAdjustmentView(saved);
    }

    @Transactional
    public AttendanceAdjustmentView rejectAdjustment(UUID adjustmentId, RejectAdjustmentRequest request) {
        UUID actor = currentActorId();
        String reviewNote = request == null ? null : blankToNull(request.reviewNote());
        if (!StringUtils.hasText(reviewNote)) {
            throw new BadRequestException("ATTENDANCE_REVIEW_NOTE_REQUIRED",
                    "A review note is required when rejecting an attendance adjustment");
        }
        DriverAttendanceAdjustment adjustment = adjustments.findByIdForUpdate(adjustmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Attendance adjustment not found: " + adjustmentId));
        if (adjustment.getStatus() != AttendanceAdjustmentStatus.PENDING) {
            throw new ConflictException("ATTENDANCE_ADJUSTMENT_ALREADY_REVIEWED",
                    "The attendance adjustment has already been reviewed");
        }
        adjustment.setStatus(AttendanceAdjustmentStatus.REJECTED);
        adjustment.setReviewedBy(actor);
        adjustment.setReviewedAt(now());
        adjustment.setReviewNote(reviewNote);
        DriverAttendanceAdjustment saved = adjustments.saveAndFlush(adjustment);
        return mapper.toAdjustmentView(saved);
    }

    // ---------------------------------------------------------------------
    // Internal helpers
    // ---------------------------------------------------------------------

    private DriverAttendanceTimelineView buildTimeline(UUID driverId, LocalDate from, LocalDate to,
            String timezone) {
        Employee driver = requireDriver(driverId);
        ZoneId zone = resolveZone(timezone);
        DateRange range = resolveRange(from, to, zone);
        OffsetDateTime now = now();

        List<DriverAttendanceShift> shiftList = shifts.findTimeline(
                driverId, range.from, range.to, AttendanceShiftStatus.VOIDED);
        List<UUID> shiftIds = shiftList.stream().map(DriverAttendanceShift::getId).toList();
        Map<UUID, List<DriverAttendanceBreak>> breaksByShift = new HashMap<>();
        if (!shiftIds.isEmpty()) {
            for (DriverAttendanceBreak item : breaks.findByShift_IdInOrderByStartedAtAsc(shiftIds)) {
                breaksByShift.computeIfAbsent(item.getShift().getId(), key -> new ArrayList<>()).add(item);
            }
        }
        Map<UUID, List<DriverAttendanceAdjustment>> adjustmentsByShift = new HashMap<>();
        if (!shiftIds.isEmpty()) {
            for (DriverAttendanceAdjustment item : adjustments.findByShift_IdInOrderByRequestedAtDesc(shiftIds)) {
                if (item.getShift() != null) {
                    adjustmentsByShift.computeIfAbsent(item.getShift().getId(), key -> new ArrayList<>()).add(item);
                }
            }
        }
        List<AttendanceShiftView> views = shiftList.stream()
                .map(shift -> mapper.toShiftView(shift,
                        breaksByShift.getOrDefault(shift.getId(), List.of()),
                        adjustmentsByShift.getOrDefault(shift.getId(), List.of()),
                        now))
                .toList();
        AttendanceShiftView active = findActiveShiftView(driverId, now);
        long pendingAdjustments = adjustments.countByEmployee_IdAndStatus(
                driverId, AttendanceAdjustmentStatus.PENDING);
        AttendanceSummaryView summary = summarize(views, pendingAdjustments);
        return new DriverAttendanceTimelineView(driverId, DriverAttendanceMapper.fullName(driver),
                range.from, range.to, zone.getId(), active, summary, views);
    }

    private AttendanceSummaryView summarize(List<AttendanceShiftView> views, long pendingAdjustments) {
        int total = views.size();
        int completed = 0;
        int active = 0;
        long gross = 0;
        long breakTotal = 0;
        long net = 0;
        long regular = 0;
        long overtime = 0;
        for (AttendanceShiftView view : views) {
            if ("COMPLETED".equals(view.status())) completed++;
            if ("OPEN".equals(view.status()) || "ON_BREAK".equals(view.status())) active++;
            gross += valueOrZero(view.grossMinutes());
            breakTotal += valueOrZero(view.breakMinutes());
            net += valueOrZero(view.netWorkMinutes());
            regular += valueOrZero(view.regularMinutes());
            overtime += valueOrZero(view.overtimeMinutes());
        }
        return new AttendanceSummaryView(total, completed, active, gross, breakTotal, net,
                regular, overtime, pendingAdjustments);
    }

    private AttendanceShiftView findActiveShiftView(UUID driverId, OffsetDateTime now) {
        return shifts.findFirstByEmployee_IdAndStatusInOrderByCheckInAtDesc(driverId, ACTIVE_STATUSES)
                .map(shift -> mapper.toShiftView(shift,
                        loadBreaks(shift.getId()),
                        loadShiftAdjustments(shift.getId()),
                        now))
                .orElse(null);
    }

    private DriverAttendanceShift requireActiveShiftForUpdate(UUID driverId) {
        List<DriverAttendanceShift> active = shifts.findActiveForUpdate(driverId, ACTIVE_STATUSES);
        if (active.isEmpty()) {
            throw new ConflictException("ATTENDANCE_NO_ACTIVE_SHIFT",
                    "The driver has no open attendance shift");
        }
        return active.getFirst();
    }

    private DriverAttendanceShift requireShift(UUID driverId, UUID shiftId) {
        return shifts.findByIdAndEmployee_Id(shiftId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Attendance shift not found: " + shiftId));
    }

    private DriverAttendanceShift requireEditableShift(UUID driverId, UUID shiftId) {
        if (shiftId == null) {
            throw new BadRequestException("ATTENDANCE_SHIFT_REQUIRED",
                    "shiftId is required for an EDIT_TIME adjustment");
        }
        DriverAttendanceShift shift = requireShift(driverId, shiftId);
        if (shift.getStatus() == AttendanceShiftStatus.VOIDED) {
            throw new ConflictException("ATTENDANCE_SHIFT_VOIDED", "A voided shift cannot be edited");
        }
        if (shift.getStatus() != AttendanceShiftStatus.COMPLETED) {
            throw new ConflictException("ATTENDANCE_SHIFT_NOT_COMPLETED",
                    "Only completed shifts can be corrected");
        }
        return shift;
    }

    private DriverAttendanceShift requireShiftForVoid(UUID driverId, UUID shiftId) {
        if (shiftId == null) {
            throw new BadRequestException("ATTENDANCE_SHIFT_REQUIRED",
                    "shiftId is required for a VOID_SHIFT adjustment");
        }
        DriverAttendanceShift shift = requireShift(driverId, shiftId);
        if (shift.getStatus() == AttendanceShiftStatus.VOIDED) {
            throw new ConflictException("ATTENDANCE_SHIFT_ALREADY_VOIDED", "The shift is already voided");
        }
        return shift;
    }

    private void ensureNoOverlap(UUID driverId, OffsetDateTime start, OffsetDateTime end, UUID excludeShiftId) {
        List<DriverAttendanceShift> overlapping = shifts.findOverlapping(
                driverId, start, end, excludeShiftId, AttendanceShiftStatus.VOIDED);
        if (overlapping != null && !overlapping.isEmpty()) {
            throw new ConflictException("ATTENDANCE_SHIFT_OVERLAP",
                    "The attendance time range overlaps with another shift for this driver");
        }
    }

    private void recalculate(DriverAttendanceShift shift, int breakMinutes) {
        int gross = DriverAttendanceMapper.minutesBetween(shift.getCheckInAt(), shift.getCheckOutAt());
        int effectiveBreak = Math.max(0, breakMinutes);
        int net = Math.max(0, gross - effectiveBreak);
        int standard = shift.getStandardShiftMinutes() == null
                ? standardShiftMinutes : shift.getStandardShiftMinutes();
        if (standard <= 0) standard = standardShiftMinutes;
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
            throw new ConflictException("ATTENDANCE_SHIFT_ALREADY_OPEN",
                    "The driver already has an open attendance shift");
        }
    }

    private List<DriverAttendanceBreak> loadBreaks(UUID shiftId) {
        List<DriverAttendanceBreak> result = breaks.findByShift_IdOrderByStartedAtAsc(shiftId);
        return result == null ? List.of() : result;
    }

    private List<DriverAttendanceAdjustment> loadShiftAdjustments(UUID shiftId) {
        List<DriverAttendanceAdjustment> result =
                adjustments.findByShift_IdInOrderByRequestedAtDesc(List.of(shiftId));
        return result == null ? List.of() : result;
    }

    private Employee requireDriver(UUID id) {
        Employee employee = employees.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Driver not found: " + id));
        if (employee.getEmployeeType() != EmployeeType.DRIVER) {
            throw driverOnlyException();
        }
        return employee;
    }

    private Employee lockDriver(UUID id) {
        Employee employee = employees.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Driver not found: " + id));
        if (employee.getEmployeeType() != EmployeeType.DRIVER) {
            throw driverOnlyException();
        }
        return employee;
    }

    private CurrentUserResponse requireDriverIdentity() {
        CurrentUserResponse identity = currentUserService.requireMappedEmployee();
        if (!identity.roles().contains(DRIVER_ROLE)) {
            throw new ForbiddenException("Driver self-service is restricted to driver accounts");
        }
        requireDriver(identity.employeeId());
        return identity;
    }

    private UUID currentActorId() {
        CurrentUserResponse identity = currentUserService.requireMappedEmployee();
        return identity.employeeId();
    }

    private static com.company.logicstic.exception.ApiException driverOnlyException() {
        return new com.company.logicstic.exception.ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                "ATTENDANCE_DRIVER_ONLY", "Attendance is only available for drivers");
    }

    private Truck resolveTruck(UUID truckId) {
        if (truckId == null) return null;
        return trucks.findById(truckId)
                .orElseThrow(() -> new ResourceNotFoundException("Truck not found: " + truckId));
    }

    private Trip resolveTrip(UUID tripId) {
        if (tripId == null) return null;
        return trips.findById(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found: " + tripId));
    }

    private OffsetDateTime requireRequestedRange(OffsetDateTime requestedIn, OffsetDateTime requestedOut) {
        if (requestedIn == null || requestedOut == null) {
            throw new BadRequestException("INVALID_ATTENDANCE_TIME_RANGE",
                    "requestedCheckInAt and requestedCheckOutAt are required");
        }
        validateTimeRange(requestedIn, requestedOut);
        return requestedIn;
    }

    private static void validateTimeRange(OffsetDateTime start, OffsetDateTime end) {
        if (start == null || end == null || end.isBefore(start)) {
            throw new BadRequestException("INVALID_ATTENDANCE_TIME_RANGE",
                    "The attendance end time must be on or after the start time");
        }
    }

    private static void validateBreakMinutes(int breakMinutes) {
        if (breakMinutes < 0) {
            throw new BadRequestException("INVALID_ATTENDANCE_BREAK_MINUTES",
                    "Break minutes cannot be negative");
        }
    }

    private static void validateLocation(BigDecimal latitude, BigDecimal longitude) {
        if ((latitude == null) != (longitude == null)) {
            throw new BadRequestException("INVALID_ATTENDANCE_LOCATION",
                    "Latitude and longitude must be supplied together");
        }
    }

    private ZoneId resolveZone(String timezone) {
        String value = StringUtils.hasText(timezone) ? timezone.trim() : defaultTimeZone;
        try {
            return ZoneId.of(value);
        } catch (DateTimeException invalid) {
            throw new BadRequestException("INVALID_ATTENDANCE_TIMEZONE",
                    "Unsupported timezone: " + value);
        }
    }

    private DateRange resolveRange(LocalDate from, LocalDate to, ZoneId zone) {
        LocalDate today = LocalDate.now(zone);
        LocalDate effectiveTo = to;
        LocalDate effectiveFrom = from;
        if (effectiveFrom == null && effectiveTo == null) {
            effectiveTo = today;
            effectiveFrom = today.minusDays(6);
        } else if (effectiveFrom == null) {
            effectiveFrom = effectiveTo.minusDays(6);
        } else if (effectiveTo == null) {
            effectiveTo = today;
        }
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BadRequestException("INVALID_ATTENDANCE_DATE_RANGE",
                    "from date must be on or before to date");
        }
        if (ChronoUnit.DAYS.between(effectiveFrom, effectiveTo) > MAX_RANGE_DAYS) {
            throw new BadRequestException("INVALID_ATTENDANCE_DATE_RANGE",
                    "The attendance date range cannot exceed " + MAX_RANGE_DAYS + " days");
        }
        return new DateRange(effectiveFrom, effectiveTo);
    }

    private static AttendanceBreakType parseBreakType(String value) {
        try {
            return AttendanceBreakType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException invalid) {
            throw new BadRequestException("INVALID_ATTENDANCE_BREAK_TYPE",
                    "Choose a supported break type: MEAL, REST, FUEL or OTHER");
        }
    }

    private static AttendanceAdjustmentType parseAdjustmentType(String value) {
        try {
            return AttendanceAdjustmentType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException invalid) {
            throw new BadRequestException("INVALID_ATTENDANCE_REQUEST_TYPE",
                    "Choose a supported adjustment type: EDIT_TIME, MANUAL_SHIFT or VOID_SHIFT");
        }
    }

    private static AttendanceShiftStatus parseOptionalShiftStatus(String value) {
        if (!StringUtils.hasText(value)) return null;
        try {
            return AttendanceShiftStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException invalid) {
            throw new BadRequestException("INVALID_ATTENDANCE_STATUS",
                    "Choose a supported attendance shift status");
        }
    }

    private static AttendanceAdjustmentStatus parseOptionalAdjustmentStatus(String value) {
        if (!StringUtils.hasText(value)) return null;
        try {
            return AttendanceAdjustmentStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException invalid) {
            throw new BadRequestException("INVALID_ATTENDANCE_STATUS",
                    "Choose a supported attendance adjustment status");
        }
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static int valueOrZero(Integer value) {
        return value == null ? 0 : value;
    }

    private record DateRange(LocalDate from, LocalDate to) {}
}
