package com.company.logicstic.service.driver;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.driverattendance.AttendanceShiftView;
import com.company.logicstic.dto.driverattendance.AttendanceSummaryView;
import com.company.logicstic.dto.driverattendance.DriverAttendanceOverviewRowView;
import com.company.logicstic.dto.driverattendance.DriverAttendanceTimelineView;
import com.company.logicstic.entity.AttendanceShiftStatus;
import com.company.logicstic.entity.DriverAttendanceAdjustment;
import com.company.logicstic.entity.DriverAttendanceBreak;
import com.company.logicstic.entity.DriverAttendanceShift;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.mapper.DriverAttendanceMapper;
import com.company.logicstic.repository.DriverAttendanceAdjustmentRepository;
import com.company.logicstic.repository.DriverAttendanceBreakRepository;
import com.company.logicstic.repository.DriverAttendanceShiftRepository;
import com.company.logicstic.repository.EmployeeRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** Attendance reads: the timeline and totals of one driver, and the overview of all drivers. */
@Service
@Transactional(readOnly = true)
public class DriverAttendanceReadService {
    private static final Set<AttendanceShiftStatus> ACTIVE_STATUSES =
            EnumSet.of(AttendanceShiftStatus.OPEN, AttendanceShiftStatus.ON_BREAK);
    private static final int MAX_RANGE_DAYS = 366;

    private final DriverAttendanceShiftRepository shifts;
    private final DriverAttendanceBreakRepository breaks;
    private final DriverAttendanceAdjustmentRepository adjustments;
    private final EmployeeRepository employees;
    private final DriverAttendanceMapper mapper;
    private final String defaultTimeZone;
    private final Clock clock;

    public DriverAttendanceReadService(
            DriverAttendanceShiftRepository shifts,
            DriverAttendanceBreakRepository breaks,
            DriverAttendanceAdjustmentRepository adjustments,
            EmployeeRepository employees,
            DriverAttendanceMapper mapper,
            @Value("${app.attendance.time-zone:Asia/Ho_Chi_Minh}") String defaultTimeZone,
            Clock clock) {
        this.shifts = shifts;
        this.breaks = breaks;
        this.adjustments = adjustments;
        this.employees = employees;
        this.mapper = mapper;
        this.defaultTimeZone = defaultTimeZone;
        this.clock = clock;
    }

    public AttendanceSummaryView getSummary(UUID driverId, LocalDate from, LocalDate to, String timezone) {
        return getTimeline(driverId, from, to, timezone).summary();
    }

    public DriverAttendanceTimelineView getTimeline(UUID driverId, LocalDate from, LocalDate to, String timezone) {
        Employee driver = requireDriver(driverId);
        ZoneId zone = AttendanceRules.zone(timezone, defaultTimeZone);
        DateRange range = resolveRange(from, to, zone);
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<AttendanceShiftView> views =
                shiftViews(shifts.findTimeline(driverId, range.from, range.to, AttendanceShiftStatus.VOIDED), now);
        return new DriverAttendanceTimelineView(
                driverId,
                DriverAttendanceMapper.fullName(driver),
                range.from,
                range.to,
                zone.getId(),
                activeShift(driverId, now),
                summarize(views),
                views);
    }

    public PagedResponse<DriverAttendanceOverviewRowView> getOverview(
            LocalDate from, LocalDate to, UUID driverId, String status, int page, int pageSize, String timezone) {
        DateRange range = resolveRange(from, to, AttendanceRules.zone(timezone, defaultTimeZone));
        AttendanceShiftStatus statusFilter = parseOptionalShiftStatus(status);
        List<Employee> drivers = driverId == null ? allDriversByName() : List.of(requireDriver(driverId));
        int currentPage = PaginationValidator.validatePage(page);
        int effectivePageSize = PaginationValidator.validatePageSize(pageSize);
        if (drivers.isEmpty()) {
            return page(List.of(), currentPage, effectivePageSize);
        }

        List<UUID> driverIds = drivers.stream().map(Employee::getId).toList();
        Map<UUID, List<DriverAttendanceShift>> shiftsByDriver = shifts
                .findByEmployeeIdsAndWorkDateBetween(driverIds, range.from, range.to, AttendanceShiftStatus.VOIDED)
                .stream()
                .filter(shift -> statusFilter == null || shift.getStatus() == statusFilter)
                .collect(Collectors.groupingBy(shift -> shift.getEmployee().getId()));
        Map<UUID, DriverAttendanceShift> activeByDriver = new HashMap<>();
        for (DriverAttendanceShift shift : shifts.findActiveByEmployeeIds(driverIds, ACTIVE_STATUSES)) {
            activeByDriver.putIfAbsent(shift.getEmployee().getId(), shift);
        }

        List<DriverAttendanceOverviewRowView> rows = new ArrayList<>();
        for (Employee driver : drivers) {
            List<DriverAttendanceShift> driverShifts = shiftsByDriver.getOrDefault(driver.getId(), List.of());
            if (statusFilter != null && driverShifts.isEmpty()) {
                continue;
            }
            rows.add(overviewRow(driver, driverShifts, activeByDriver.get(driver.getId())));
        }
        return page(rows, currentPage, effectivePageSize);
    }

    private List<Employee> allDriversByName() {
        return employees.findAllByEmployeeType(EmployeeType.DRIVER).stream()
                .sorted(Comparator.comparing(
                                (Employee e) -> Objects.requireNonNullElse(DriverAttendanceMapper.fullName(e), ""),
                                String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Employee::getId))
                .toList();
    }

    private static DriverAttendanceOverviewRowView overviewRow(
            Employee driver, List<DriverAttendanceShift> shifts, DriverAttendanceShift active) {
        return new DriverAttendanceOverviewRowView(
                driver.getId(),
                DriverAttendanceMapper.fullName(driver),
                shifts.size(),
                count(shifts, EnumSet.of(AttendanceShiftStatus.COMPLETED)),
                count(shifts, ACTIVE_STATUSES),
                total(shifts, DriverAttendanceShift::getGrossMinutes),
                total(shifts, DriverAttendanceShift::getBreakMinutes),
                total(shifts, DriverAttendanceShift::getNetWorkMinutes),
                total(shifts, DriverAttendanceShift::getRegularMinutes),
                total(shifts, DriverAttendanceShift::getOvertimeMinutes),
                active == null || active.getStatus() == null
                        ? null
                        : active.getStatus().name(),
                active == null ? null : active.getCheckInAt());
    }

    private static int count(List<DriverAttendanceShift> shifts, Set<AttendanceShiftStatus> statuses) {
        return (int) shifts.stream()
                .filter(shift -> statuses.contains(shift.getStatus()))
                .count();
    }

    private static <T> long total(List<T> items, Function<T, Integer> minutes) {
        return items.stream()
                .map(minutes)
                .filter(Objects::nonNull)
                .mapToLong(Integer::longValue)
                .sum();
    }

    private static PagedResponse<DriverAttendanceOverviewRowView> page(
            List<DriverAttendanceOverviewRowView> rows, int page, int pageSize) {
        int totalItems = rows.size();
        int totalPages = (int) Math.ceil((double) totalItems / pageSize);
        int fromIndex = Math.min((page - 1) * pageSize, totalItems);
        int toIndex = Math.min(fromIndex + pageSize, totalItems);
        return new PagedResponse<>(
                rows.subList(fromIndex, toIndex), totalItems, totalPages, page, pageSize, toIndex < totalItems);
    }

    private List<AttendanceShiftView> shiftViews(List<DriverAttendanceShift> shiftList, OffsetDateTime now) {
        if (shiftList.isEmpty()) {
            return List.of();
        }
        List<UUID> shiftIds =
                shiftList.stream().map(DriverAttendanceShift::getId).toList();
        Map<UUID, List<DriverAttendanceBreak>> breaksByShift =
                breaks.findByShift_IdInOrderByStartedAtAsc(shiftIds).stream()
                        .collect(Collectors.groupingBy(item -> item.getShift().getId()));
        Map<UUID, List<DriverAttendanceAdjustment>> adjustmentsByShift =
                adjustments.findByShift_IdInOrderByRequestedAtDesc(shiftIds).stream()
                        .collect(Collectors.groupingBy(item -> item.getShift().getId()));
        return shiftList.stream()
                .map(shift -> mapper.toShiftView(
                        shift,
                        breaksByShift.getOrDefault(shift.getId(), List.of()),
                        adjustmentsByShift.getOrDefault(shift.getId(), List.of()),
                        now))
                .toList();
    }

    private AttendanceShiftView activeShift(UUID driverId, OffsetDateTime now) {
        return shifts.findFirstByEmployee_IdAndStatusInOrderByCheckInAtDesc(driverId, ACTIVE_STATUSES)
                .map(shift -> shiftViews(List.of(shift), now).getFirst())
                .orElse(null);
    }

    private static AttendanceSummaryView summarize(List<AttendanceShiftView> views) {
        return new AttendanceSummaryView(
                views.size(),
                (int) views.stream().filter(v -> "COMPLETED".equals(v.status())).count(),
                (int) views.stream()
                        .filter(v -> "OPEN".equals(v.status()) || "ON_BREAK".equals(v.status()))
                        .count(),
                total(views, AttendanceShiftView::grossMinutes),
                total(views, AttendanceShiftView::breakMinutes),
                total(views, AttendanceShiftView::netWorkMinutes),
                total(views, AttendanceShiftView::regularMinutes),
                total(views, AttendanceShiftView::overtimeMinutes));
    }

    private Employee requireDriver(UUID id) {
        return AttendanceRules.driver(employees.findById(id), id);
    }

    private DateRange resolveRange(LocalDate from, LocalDate to, ZoneId zone) {
        LocalDate today = LocalDate.now(clock.withZone(zone));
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
            throw new BadRequestException("INVALID_ATTENDANCE_DATE_RANGE", "from date must be on or before to date");
        }
        if (ChronoUnit.DAYS.between(effectiveFrom, effectiveTo) > MAX_RANGE_DAYS) {
            throw new BadRequestException(
                    "INVALID_ATTENDANCE_DATE_RANGE",
                    "The attendance date range cannot exceed " + MAX_RANGE_DAYS + " days");
        }
        return new DateRange(effectiveFrom, effectiveTo);
    }

    private static AttendanceShiftStatus parseOptionalShiftStatus(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return AttendanceShiftStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException invalid) {
            throw new BadRequestException("INVALID_ATTENDANCE_STATUS", "Choose a supported attendance shift status");
        }
    }

    private record DateRange(LocalDate from, LocalDate to) {}
}
