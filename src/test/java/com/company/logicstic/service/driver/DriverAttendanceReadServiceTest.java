package com.company.logicstic.service.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.company.logicstic.entity.AttendanceBreakType;
import com.company.logicstic.entity.AttendanceShiftSource;
import com.company.logicstic.entity.AttendanceShiftStatus;
import com.company.logicstic.entity.DriverAttendanceBreak;
import com.company.logicstic.entity.DriverAttendanceShift;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.mapper.DriverAttendanceMapper;
import com.company.logicstic.repository.DriverAttendanceAdjustmentRepository;
import com.company.logicstic.repository.DriverAttendanceBreakRepository;
import com.company.logicstic.repository.DriverAttendanceShiftRepository;
import com.company.logicstic.repository.EmployeeRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DriverAttendanceReadServiceTest {
    private static final LocalDate FROM = LocalDate.of(2026, 12, 10);
    private static final LocalDate TO = LocalDate.of(2026, 12, 16);
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    private final UUID driverId = UUID.randomUUID();
    private final DriverAttendanceShiftRepository shifts = mock(DriverAttendanceShiftRepository.class);
    private final DriverAttendanceBreakRepository breaks = mock(DriverAttendanceBreakRepository.class);
    private final EmployeeRepository employees = mock(EmployeeRepository.class);
    private final DriverAttendanceReadService service = new DriverAttendanceReadService(
            shifts,
            breaks,
            mock(DriverAttendanceAdjustmentRepository.class),
            employees,
            new DriverAttendanceMapper(),
            "Asia/Ho_Chi_Minh",
            Clock.fixed(NOW, ZoneOffset.UTC));
    private Employee driver;

    @BeforeEach
    void setUp() {
        driver = employee(driverId, "Nguyễn", "Văn A");
        when(employees.findById(driverId)).thenReturn(Optional.of(driver));
    }

    @Test
    void timelineAddsUpCompletedShiftsAndShowsTheActiveOneLive() {
        DriverAttendanceShift first = shift(driver, AttendanceShiftStatus.COMPLETED, 540, 60, 480, 480, 0);
        DriverAttendanceShift second = shift(driver, AttendanceShiftStatus.COMPLETED, 570, 60, 510, 480, 30);
        DriverAttendanceShift active = shift(driver, AttendanceShiftStatus.ON_BREAK, null, null, null, null, null);
        active.setCheckInAt(OffsetDateTime.parse("2026-12-16T07:00:00Z"));
        DriverAttendanceBreak meal = new DriverAttendanceBreak();
        meal.setId(UUID.randomUUID());
        meal.setShift(active);
        meal.setBreakType(AttendanceBreakType.MEAL);
        meal.setStartedAt(OffsetDateTime.parse("2026-12-16T09:30:00Z"));
        when(shifts.findTimeline(driverId, FROM, TO, AttendanceShiftStatus.VOIDED))
                .thenReturn(List.of(first, second, active));
        when(shifts.findFirstByEmployee_IdAndStatusInOrderByCheckInAtDesc(eq(driverId), anyCollection()))
                .thenReturn(Optional.of(active));
        when(breaks.findByShift_IdInOrderByStartedAtAsc(anyCollection())).thenReturn(List.of(meal));

        var timeline = service.getTimeline(driverId, FROM, TO, null);

        assertEquals(driverId, timeline.driverId());
        assertEquals("Nguyễn Văn A", timeline.driverName());
        assertEquals("Asia/Ho_Chi_Minh", timeline.timezone());
        assertEquals(active.getId(), timeline.activeShift().id());
        assertEquals(180, timeline.activeShift().elapsedMinutes());
        assertEquals(30, timeline.activeShift().breakMinutes());
        assertEquals(1, timeline.activeShift().breaks().size());
        assertEquals(3, timeline.shifts().size());
        assertEquals(3, timeline.summary().totalShifts());
        assertEquals(2, timeline.summary().completedShifts());
        assertEquals(1, timeline.summary().activeShifts());
        assertEquals(540 + 570 + 180, timeline.summary().totalGrossMinutes());
        assertEquals(60 + 60 + 30, timeline.summary().totalBreakMinutes());
        assertEquals(480 + 510 + 150, timeline.summary().totalNetWorkMinutes());
        assertEquals(480 + 480 + 150, timeline.summary().totalRegularMinutes());
        assertEquals(30, timeline.summary().totalOvertimeMinutes());
        assertEquals(timeline.summary(), service.getSummary(driverId, FROM, TO, null));
    }

    @Test
    void aTimelineWithoutDatesCoversTheLastSevenVietnameseDays() {
        // 18:00 UTC on 16 December is already the 17th in Vietnam.
        var late = new DriverAttendanceReadService(
                shifts,
                breaks,
                mock(DriverAttendanceAdjustmentRepository.class),
                employees,
                new DriverAttendanceMapper(),
                "Asia/Ho_Chi_Minh",
                Clock.fixed(Instant.parse("2026-12-16T18:00:00Z"), ZoneOffset.UTC));

        var timeline = late.getTimeline(driverId, null, null, null);

        assertEquals(LocalDate.of(2026, 12, 11), timeline.fromDate());
        assertEquals(LocalDate.of(2026, 12, 17), timeline.toDate());
        assertNull(timeline.activeShift());
    }

    @Test
    void anEmployeeWhoIsNotADriverIsRejectedWithItsOwnCode() {
        driver.setEmployeeType(EmployeeType.OFFICE_STAFF);

        ApiException error = assertThrows(ApiException.class, () -> service.getTimeline(driverId, null, null, null));

        assertEquals(422, error.getStatus().value());
        assertEquals("ATTENDANCE_DRIVER_ONLY", error.getCode());
    }

    @Test
    void overviewOfOneDriverIsReturned() {
        var page = service.getOverview(FROM, TO, driverId, null, 1, 20, null);

        assertEquals(1, page.totalItems());
        assertEquals(driverId, page.items().getFirst().driverId());
    }

    @Test
    void overviewListsDriversByNameWithTheirTotalsPageByPage() {
        Employee binh = employee(UUID.randomUUID(), "bình", "An");
        Employee cuong = employee(UUID.randomUUID(), "Cường", "Lê");
        when(employees.findAllByEmployeeType(EmployeeType.DRIVER)).thenReturn(List.of(driver, cuong, binh));
        DriverAttendanceShift open = shift(cuong, AttendanceShiftStatus.OPEN, null, null, null, null, null);
        when(shifts.findByEmployeeIdsAndWorkDateBetween(
                        anyCollection(), eq(FROM), eq(TO), eq(AttendanceShiftStatus.VOIDED)))
                .thenReturn(List.of(
                        shift(driver, AttendanceShiftStatus.COMPLETED, 480, 0, 480, 480, 0),
                        shift(driver, AttendanceShiftStatus.COMPLETED, 600, 60, 540, 480, 60),
                        open));
        when(shifts.findActiveByEmployeeIds(anyCollection(), anyCollection())).thenReturn(List.of(open));

        var first = service.getOverview(FROM, TO, null, null, 1, 2, null);
        var second = service.getOverview(FROM, TO, null, null, 2, 2, null);

        assertEquals(
                List.of("bình An", "Cường Lê"),
                first.items().stream().map(r -> r.driverName()).toList());
        assertEquals(3, first.totalItems());
        assertEquals("OPEN", first.items().get(1).activeShiftStatus());
        assertEquals(1, first.items().get(1).activeShifts());
        var row = second.items().getFirst();
        assertEquals(driverId, row.driverId());
        assertEquals(2, row.totalShifts());
        assertEquals(2, row.completedShifts());
        assertEquals(1080, row.totalGrossMinutes());
        assertEquals(60, row.totalBreakMinutes());
        assertEquals(1020, row.totalNetWorkMinutes());
        assertEquals(960, row.totalRegularMinutes());
        assertEquals(60, row.totalOvertimeMinutes());
        assertNull(row.activeShiftStatus());

        var onlyOpen = service.getOverview(FROM, TO, null, "open", 1, 20, null);
        assertEquals(
                List.of("Cường Lê"),
                onlyOpen.items().stream().map(r -> r.driverName()).toList());
    }

    private static Employee employee(UUID id, String firstName, String lastName) {
        Employee employee = new Employee();
        employee.setId(id);
        employee.setFirstName(firstName);
        employee.setLastName(lastName);
        employee.setEmployeeType(EmployeeType.DRIVER);
        return employee;
    }

    private static DriverAttendanceShift shift(
            Employee driver,
            AttendanceShiftStatus status,
            Integer gross,
            Integer breakMinutes,
            Integer net,
            Integer regular,
            Integer overtime) {
        DriverAttendanceShift shift = new DriverAttendanceShift();
        shift.setId(UUID.randomUUID());
        shift.setEmployee(driver);
        shift.setWorkDate(TO);
        shift.setStatus(status);
        shift.setSource(AttendanceShiftSource.ADMIN_MANUAL);
        shift.setCheckInAt(OffsetDateTime.parse("2026-12-16T01:00:00Z"));
        shift.setGrossMinutes(gross);
        shift.setBreakMinutes(breakMinutes);
        shift.setNetWorkMinutes(net);
        shift.setRegularMinutes(regular);
        shift.setOvertimeMinutes(overtime);
        shift.setStandardShiftMinutes(480);
        shift.setVersion(1L);
        return shift;
    }
}
