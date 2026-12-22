package com.company.logicstic.service.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.CurrentUserResponse;
import com.company.logicstic.dto.driverattendance.AttendanceShiftView;
import com.company.logicstic.dto.driverattendance.ManualShiftRequest;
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
import com.company.logicstic.entity.TenantRole;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.mapper.DriverAttendanceMapper;
import com.company.logicstic.repository.DriverAttendanceAdjustmentRepository;
import com.company.logicstic.repository.DriverAttendanceBreakRepository;
import com.company.logicstic.repository.DriverAttendanceShiftRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TruckRepository;
import com.company.logicstic.service.system.CurrentUserService;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DriverAttendanceServiceTest {

    private final UUID driverId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private DriverAttendanceShiftRepository shifts;
    private DriverAttendanceBreakRepository breaks;
    private DriverAttendanceAdjustmentRepository adjustments;
    private EmployeeRepository employees;
    private TruckRepository trucks;
    private TripRepository trips;
    private CurrentUserService currentUserService;
    private TestDriverAttendanceService service;
    private Employee driver;
    private OffsetDateTime fixedNow;

    @BeforeEach
    void setUp() {
        shifts = mock(DriverAttendanceShiftRepository.class);
        breaks = mock(DriverAttendanceBreakRepository.class);
        adjustments = mock(DriverAttendanceAdjustmentRepository.class);
        employees = mock(EmployeeRepository.class);
        trucks = mock(TruckRepository.class);
        trips = mock(TripRepository.class);
        currentUserService = mock(CurrentUserService.class);

        driver = new Employee();
        driver.setId(driverId);
        driver.setFirstName("Nguyễn");
        driver.setLastName("Văn A");
        driver.setEmployeeType(EmployeeType.DRIVER);
        TenantRole role = new TenantRole();
        role.setNormalizedName("DRIVER");
        driver.setRole(role);

        when(employees.findById(driverId)).thenReturn(Optional.of(driver));
        when(employees.findByIdForUpdate(driverId)).thenReturn(Optional.of(driver));
        when(currentUserService.requireMappedEmployee())
                .thenReturn(new CurrentUserResponse("subject", "driver@test", "tenant", List.of("DRIVER"), driverId));

        fixedNow = OffsetDateTime.parse("2026-12-16T10:00:00Z");
        service = buildService(fixedNow);
    }

    private TestDriverAttendanceService buildService(OffsetDateTime now) {
        return new TestDriverAttendanceService(
                shifts,
                breaks,
                adjustments,
                employees,
                trucks,
                trips,
                new DriverAttendanceMapper(),
                currentUserService,
                now);
    }

    @Test
    void adminManualShiftCalculatesMinutesAndWritesApprovedAudit() {
        service = buildService(fixedNow);
        when(currentUserService.requireMappedEmployee())
                .thenReturn(new CurrentUserResponse("admin", "admin@test", "tenant", List.of("ADMIN"), actorId));
        when(shifts.findOverlapping(eq(driverId), any(), any(), any(), eq(AttendanceShiftStatus.VOIDED)))
                .thenReturn(List.of());
        when(shifts.saveAndFlush(any(DriverAttendanceShift.class))).thenAnswer(call -> {
            DriverAttendanceShift saved = call.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        when(adjustments.saveAndFlush(any(DriverAttendanceAdjustment.class))).thenAnswer(call -> call.getArgument(0));

        AttendanceShiftView view = service.createManualShift(
                driverId,
                new ManualShiftRequest(
                        OffsetDateTime.parse("2026-12-16T01:00:00Z"),
                        OffsetDateTime.parse("2026-12-16T09:30:00Z"),
                        60,
                        null,
                        null,
                        "Kho A",
                        "Kho B",
                        "Chấm công hộ",
                        null,
                        "Tài xế báo trùng ca"));

        assertEquals("COMPLETED", view.status());
        assertEquals("ADMIN_MANUAL", view.source());
        assertEquals(LocalDate.of(2026, 12, 16), view.workDate());
        assertEquals(510, view.grossMinutes());
        assertEquals(60, view.breakMinutes());
        assertEquals(450, view.netWorkMinutes());
        assertEquals(450, view.regularMinutes());
        assertEquals(0, view.overtimeMinutes());
        assertEquals(1, view.adjustments().size());
        assertEquals("MANUAL_SHIFT", view.adjustments().getFirst().requestType());
        assertEquals("APPROVED", view.adjustments().getFirst().status());
        assertEquals("Tài xế báo trùng ca", view.adjustments().getFirst().reason());
    }

    @Test
    void adminManualShiftRejectsOverlappingShift() {
        when(currentUserService.requireMappedEmployee())
                .thenReturn(new CurrentUserResponse("admin", "admin@test", "tenant", List.of("ADMIN"), actorId));
        when(shifts.findOverlapping(eq(driverId), any(), any(), any(), eq(AttendanceShiftStatus.VOIDED)))
                .thenReturn(List.of(new DriverAttendanceShift()));

        ConflictException error = assertThrows(
                ConflictException.class,
                () -> service.createManualShift(
                        driverId,
                        new ManualShiftRequest(
                                OffsetDateTime.parse("2026-12-16T01:00:00Z"),
                                OffsetDateTime.parse("2026-12-16T09:00:00Z"),
                                0,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                "Trùng ca")));
        assertEquals("ATTENDANCE_SHIFT_OVERLAP", error.getCode());
        verify(shifts, never()).saveAndFlush(any());
    }

    @Test
    void adminUpdateShiftChecksExpectedVersionAndAuditsEdit() {
        when(currentUserService.requireMappedEmployee())
                .thenReturn(new CurrentUserResponse("admin", "admin@test", "tenant", List.of("ADMIN"), actorId));
        DriverAttendanceShift shift = completedShift();
        shift.setVersion(2L);
        when(shifts.findByIdAndEmployee_Id(shift.getId(), driverId)).thenReturn(Optional.of(shift));
        when(shifts.findOverlapping(eq(driverId), any(), any(), eq(shift.getId()), eq(AttendanceShiftStatus.VOIDED)))
                .thenReturn(List.of());
        when(shifts.saveAndFlush(any(DriverAttendanceShift.class))).thenAnswer(call -> call.getArgument(0));
        when(adjustments.saveAndFlush(any(DriverAttendanceAdjustment.class))).thenAnswer(call -> call.getArgument(0));

        ConflictException stale = assertThrows(
                ConflictException.class,
                () -> service.updateShift(
                        driverId,
                        shift.getId(),
                        new UpdateShiftRequest(
                                OffsetDateTime.parse("2026-12-16T01:00:00Z"),
                                OffsetDateTime.parse("2026-12-16T10:00:00Z"),
                                30,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                "Sửa giờ",
                                1L)));
        assertEquals("CONCURRENT_MODIFICATION_CONFLICT", stale.getCode());

        AttendanceShiftView view = service.updateShift(
                driverId,
                shift.getId(),
                new UpdateShiftRequest(
                        OffsetDateTime.parse("2026-12-16T01:00:00Z"),
                        OffsetDateTime.parse("2026-12-16T10:00:00Z"),
                        30,
                        null,
                        null,
                        "Kho A",
                        "Kho B",
                        "Sửa giờ ra",
                        null,
                        "Sửa giờ",
                        2L));

        assertTrue(view.isAdjusted());
        assertEquals(540, view.grossMinutes());
        assertEquals(30, view.breakMinutes());
        assertEquals(510, view.netWorkMinutes());
        assertEquals(480, view.regularMinutes());
        assertEquals(30, view.overtimeMinutes());

        ArgumentCaptor<DriverAttendanceAdjustment> auditCaptor =
                ArgumentCaptor.forClass(DriverAttendanceAdjustment.class);
        verify(adjustments).saveAndFlush(auditCaptor.capture());
        DriverAttendanceAdjustment audit = auditCaptor.getValue();
        assertEquals(AttendanceAdjustmentType.EDIT_TIME, audit.getRequestType());
        assertEquals(AttendanceAdjustmentStatus.APPROVED, audit.getStatus());
        assertEquals(offset("2026-12-16T00:00:00Z"), audit.getPreviousCheckInAt());
        assertEquals(offset("2026-12-16T09:00:00Z"), audit.getPreviousCheckOutAt());
        assertEquals(60, audit.getPreviousBreakMinutes());
        assertEquals(offset("2026-12-16T01:00:00Z"), audit.getRequestedCheckInAt());
        assertEquals(30, audit.getRequestedBreakMinutes());
        assertEquals(actorId, audit.getRequestedBy());
        assertEquals(actorId, audit.getReviewedBy());
    }

    @Test
    void adminVoidShiftClosesAnOpenBreakAndWritesApprovedAudit() {
        when(currentUserService.requireMappedEmployee())
                .thenReturn(new CurrentUserResponse("admin", "admin@test", "tenant", List.of("ADMIN"), actorId));
        DriverAttendanceShift shift = activeShift(AttendanceShiftStatus.ON_BREAK, fixedNow.minusHours(3));
        DriverAttendanceBreak open = new DriverAttendanceBreak();
        open.setId(UUID.randomUUID());
        open.setShift(shift);
        open.setBreakType(AttendanceBreakType.MEAL);
        open.setStartedAt(fixedNow.minusMinutes(30));
        when(shifts.findByIdAndEmployee_Id(shift.getId(), driverId)).thenReturn(Optional.of(shift));
        when(breaks.findByShift_IdOrderByStartedAtAsc(shift.getId())).thenReturn(List.of(open));
        when(shifts.saveAndFlush(any(DriverAttendanceShift.class))).thenAnswer(call -> call.getArgument(0));
        when(adjustments.saveAndFlush(any(DriverAttendanceAdjustment.class))).thenAnswer(call -> call.getArgument(0));

        AttendanceShiftView view = service.voidShift(driverId, shift.getId(), new VoidShiftRequest(" Ca mở nhầm "));

        assertEquals("VOIDED", view.status());
        assertEquals(fixedNow, open.getEndedAt());
        assertEquals(30, open.getDurationMinutes());
        ArgumentCaptor<DriverAttendanceAdjustment> auditCaptor =
                ArgumentCaptor.forClass(DriverAttendanceAdjustment.class);
        verify(adjustments).saveAndFlush(auditCaptor.capture());
        DriverAttendanceAdjustment audit = auditCaptor.getValue();
        assertEquals(AttendanceAdjustmentType.VOID_SHIFT, audit.getRequestType());
        assertEquals(AttendanceAdjustmentStatus.APPROVED, audit.getStatus());
        assertEquals(shift.getCheckInAt(), audit.getPreviousCheckInAt());
        assertEquals("Ca mở nhầm", audit.getReason());
        assertEquals(actorId, audit.getRequestedBy());

        ConflictException again = assertThrows(
                ConflictException.class,
                () -> service.voidShift(driverId, shift.getId(), new VoidShiftRequest("Lần hai")));
        assertEquals("ATTENDANCE_SHIFT_ALREADY_VOIDED", again.getCode());
    }

    @Test
    void timelineAggregatesShifts() {
        DriverAttendanceShift first = completedShift();
        first.setGrossMinutes(540);
        first.setBreakMinutes(60);
        first.setNetWorkMinutes(480);
        first.setRegularMinutes(480);
        first.setOvertimeMinutes(0);
        DriverAttendanceShift second = completedShift();
        second.setId(UUID.randomUUID());
        second.setWorkDate(LocalDate.of(2026, 12, 15));
        second.setGrossMinutes(570);
        second.setBreakMinutes(60);
        second.setNetWorkMinutes(510);
        second.setRegularMinutes(480);
        second.setOvertimeMinutes(30);
        when(shifts.findTimeline(
                        driverId, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 16), AttendanceShiftStatus.VOIDED))
                .thenReturn(List.of(first, second));
        when(shifts.findFirstByEmployee_IdAndStatusInOrderByCheckInAtDesc(eq(driverId), anyCollection()))
                .thenReturn(Optional.empty());
        when(breaks.findByShift_IdInOrderByStartedAtAsc(anyCollection())).thenReturn(List.of());
        when(adjustments.findByShift_IdInOrderByRequestedAtDesc(anyCollection()))
                .thenReturn(List.of());

        var timeline = service.getTimeline(driverId, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 16), null);

        assertEquals(driverId, timeline.driverId());
        assertEquals("Nguyễn Văn A", timeline.driverName());
        assertEquals("Asia/Ho_Chi_Minh", timeline.timezone());
        assertNull(timeline.activeShift());
        assertEquals(2, timeline.shifts().size());
        assertEquals(2, timeline.summary().totalShifts());
        assertEquals(2, timeline.summary().completedShifts());
        assertEquals(1110, timeline.summary().totalGrossMinutes());
        assertEquals(120, timeline.summary().totalBreakMinutes());
        assertEquals(990, timeline.summary().totalNetWorkMinutes());
        assertEquals(960, timeline.summary().totalRegularMinutes());
        assertEquals(30, timeline.summary().totalOvertimeMinutes());
    }

    @Test
    void adminEndpointsRejectNonDriverWithDomainCode() {
        Employee office = new Employee();
        office.setId(driverId);
        office.setEmployeeType(EmployeeType.OFFICE_STAFF);
        when(employees.findById(driverId)).thenReturn(Optional.of(office));
        when(employees.findByIdForUpdate(driverId)).thenReturn(Optional.of(office));

        ApiException readError =
                assertThrows(ApiException.class, () -> service.getTimeline(driverId, null, null, null));
        assertEquals(422, readError.getStatus().value());
        assertEquals("ATTENDANCE_DRIVER_ONLY", readError.getCode());

        ApiException writeError = assertThrows(
                ApiException.class,
                () -> service.createManualShift(
                        driverId,
                        new ManualShiftRequest(
                                fixedNow.minusHours(2),
                                fixedNow.minusHours(1),
                                0,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                "Test")));
        assertEquals(422, writeError.getStatus().value());
        assertEquals("ATTENDANCE_DRIVER_ONLY", writeError.getCode());
    }

    @Test
    void overviewReturnsPerDriverAggregates() {
        DriverAttendanceShift completed = completedShift();
        completed.setGrossMinutes(480);
        completed.setNetWorkMinutes(480);
        completed.setRegularMinutes(480);
        when(employees.findAllByEmployeeType(EmployeeType.DRIVER)).thenReturn(List.of(driver));
        when(shifts.findByEmployeeIdsAndWorkDateBetween(
                        anyCollection(),
                        eq(LocalDate.of(2026, 12, 10)),
                        eq(LocalDate.of(2026, 12, 16)),
                        eq(AttendanceShiftStatus.VOIDED)))
                .thenReturn(List.of(completed));
        when(shifts.findActiveByEmployeeIds(anyCollection(), anyCollection())).thenReturn(List.of());

        var page = service.getOverview(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 16), null, null, 1, 20, null);

        assertEquals(1, page.items().size());
        var row = page.items().getFirst();
        assertEquals(driverId, row.driverId());
        assertEquals("Nguyễn Văn A", row.driverName());
        assertEquals(1, row.totalShifts());
        assertEquals(1, row.completedShifts());
        assertEquals(480, row.totalGrossMinutes());
        assertNull(row.activeShiftStatus());
    }

    private DriverAttendanceShift activeShift(AttendanceShiftStatus status, OffsetDateTime checkInAt) {
        DriverAttendanceShift shift = new DriverAttendanceShift();
        shift.setId(UUID.randomUUID());
        shift.setEmployee(driver);
        shift.setWorkDate(checkInAt
                .atZoneSameInstant(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                .toLocalDate());
        shift.setStatus(status);
        shift.setSource(AttendanceShiftSource.DRIVER_SELF);
        shift.setCheckInAt(checkInAt);
        shift.setStandardShiftMinutes(480);
        shift.setVersion(1L);
        return shift;
    }

    private DriverAttendanceShift completedShift() {
        DriverAttendanceShift shift = new DriverAttendanceShift();
        shift.setId(UUID.randomUUID());
        shift.setEmployee(driver);
        shift.setWorkDate(LocalDate.of(2026, 12, 16));
        shift.setStatus(AttendanceShiftStatus.COMPLETED);
        shift.setSource(AttendanceShiftSource.DRIVER_SELF);
        shift.setCheckInAt(offset("2026-12-16T00:00:00Z"));
        shift.setCheckOutAt(offset("2026-12-16T09:00:00Z"));
        shift.setGrossMinutes(540);
        shift.setBreakMinutes(60);
        shift.setNetWorkMinutes(480);
        shift.setRegularMinutes(480);
        shift.setOvertimeMinutes(0);
        shift.setStandardShiftMinutes(480);
        shift.setVersion(1L);
        return shift;
    }

    private static OffsetDateTime offset(String value) {
        return OffsetDateTime.parse(value);
    }

    private static class TestDriverAttendanceService extends DriverAttendanceService {
        private final OffsetDateTime fixed;

        TestDriverAttendanceService(
                DriverAttendanceShiftRepository shifts,
                DriverAttendanceBreakRepository breaks,
                DriverAttendanceAdjustmentRepository adjustments,
                EmployeeRepository employees,
                TruckRepository trucks,
                TripRepository trips,
                DriverAttendanceMapper mapper,
                CurrentUserService currentUserService,
                OffsetDateTime fixed) {
            super(
                    shifts,
                    breaks,
                    adjustments,
                    employees,
                    trucks,
                    trips,
                    mapper,
                    currentUserService,
                    "Asia/Ho_Chi_Minh",
                    480);
            this.fixed = fixed;
        }

        @Override
        OffsetDateTime now() {
            return fixed;
        }
    }
}
