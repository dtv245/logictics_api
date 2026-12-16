package com.company.logicstic.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.CurrentUserResponse;
import com.company.logicstic.dto.driverattendance.ApproveAdjustmentRequest;
import com.company.logicstic.dto.driverattendance.AttendanceShiftView;
import com.company.logicstic.dto.driverattendance.CheckInRequest;
import com.company.logicstic.dto.driverattendance.CheckOutRequest;
import com.company.logicstic.dto.driverattendance.CreateAttendanceAdjustmentRequest;
import com.company.logicstic.dto.driverattendance.ManualShiftRequest;
import com.company.logicstic.dto.driverattendance.RejectAdjustmentRequest;
import com.company.logicstic.dto.driverattendance.StartBreakRequest;
import com.company.logicstic.dto.driverattendance.UpdateShiftRequest;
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
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.mapper.DriverAttendanceMapper;
import com.company.logicstic.repository.DriverAttendanceAdjustmentRepository;
import com.company.logicstic.repository.DriverAttendanceBreakRepository;
import com.company.logicstic.repository.DriverAttendanceShiftRepository;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TruckRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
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
        when(currentUserService.requireMappedEmployee()).thenReturn(
                new CurrentUserResponse("subject", "driver@test", "tenant", List.of("DRIVER"), driverId));

        fixedNow = OffsetDateTime.parse("2026-12-16T10:00:00Z");
        service = buildService(fixedNow);
    }

    private TestDriverAttendanceService buildService(OffsetDateTime now) {
        return new TestDriverAttendanceService(shifts, breaks, adjustments, employees, trucks, trips,
                new DriverAttendanceMapper(), currentUserService, now);
    }

    @Test
    void checkInCreatesOpenShiftWithVietnamWorkDateAndBlocksSecondOpenShift() {
        OffsetDateTime lateEveningUtc = OffsetDateTime.parse("2026-12-16T18:30:00Z");
        service = buildService(lateEveningUtc);
        when(shifts.findActiveForUpdate(eq(driverId), anyCollection())).thenReturn(List.of());
        when(shifts.saveAndFlush(any(DriverAttendanceShift.class))).thenAnswer(call -> {
            DriverAttendanceShift saved = call.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        AttendanceShiftView view = service.checkIn(new CheckInRequest(
                new BigDecimal("10.7626220"), new BigDecimal("106.6601720"),
                "HCM", null, null, "Bắt đầu ca", "Asia/Ho_Chi_Minh"));

        assertEquals("OPEN", view.status());
        assertEquals("DRIVER_SELF", view.source());
        assertEquals(LocalDate.of(2026, 12, 17), view.workDate());
        assertEquals(lateEveningUtc, view.checkInAt());
        assertEquals(480, view.standardShiftMinutes());
        assertEquals(0, view.elapsedMinutes());

        when(shifts.findActiveForUpdate(eq(driverId), anyCollection()))
                .thenReturn(List.of(new DriverAttendanceShift()));
        ConflictException conflict = assertThrows(ConflictException.class, () -> service.checkIn(null));
        assertEquals("ATTENDANCE_SHIFT_ALREADY_OPEN", conflict.getCode());
    }

    @Test
    void checkInRejectsPartialLocationCoordinates() {
        BadRequestException error = assertThrows(BadRequestException.class,
                () -> service.checkIn(new CheckInRequest(new BigDecimal("10.0"), null,
                        null, null, null, null, null)));
        assertEquals("INVALID_ATTENDANCE_LOCATION", error.getCode());
        verify(shifts, never()).saveAndFlush(any());
    }

    @Test
    void startBreakRejectsDuplicateOpenBreak() {
        DriverAttendanceShift shift = activeShift(AttendanceShiftStatus.OPEN, fixedNow.minusHours(2));
        when(shifts.findActiveForUpdate(eq(driverId), anyCollection())).thenReturn(List.of(shift));
        when(breaks.findByShift_IdOrderByStartedAtAsc(shift.getId())).thenReturn(List.of());
        when(breaks.saveAndFlush(any(DriverAttendanceBreak.class))).thenAnswer(call -> {
            DriverAttendanceBreak saved = call.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        when(shifts.saveAndFlush(any(DriverAttendanceShift.class))).thenAnswer(call -> call.getArgument(0));

        AttendanceShiftView view = service.startBreak(new StartBreakRequest(
                "meal", null, null, "Lunch"));

        assertEquals("ON_BREAK", view.status());
        assertEquals(1, view.breaks().size());
        assertEquals("MEAL", view.breaks().getFirst().breakType());
        assertEquals(AttendanceShiftStatus.ON_BREAK, shift.getStatus());

        DriverAttendanceBreak openBreak = new DriverAttendanceBreak();
        openBreak.setId(UUID.randomUUID());
        openBreak.setStartedAt(fixedNow.minusMinutes(5));
        when(breaks.findByShift_IdOrderByStartedAtAsc(shift.getId())).thenReturn(List.of(openBreak));
        ConflictException conflict = assertThrows(ConflictException.class,
                () -> service.startBreak(new StartBreakRequest("REST", null, null, null)));
        assertEquals("ATTENDANCE_BREAK_ALREADY_OPEN", conflict.getCode());
    }

    @Test
    void endBreakClosesOpenBreakAndReturnsShiftToOpen() {
        DriverAttendanceShift shift = activeShift(AttendanceShiftStatus.ON_BREAK, fixedNow.minusHours(3));
        DriverAttendanceBreak open = new DriverAttendanceBreak();
        open.setId(UUID.randomUUID());
        open.setShift(shift);
        open.setBreakType(AttendanceBreakType.MEAL);
        open.setStartedAt(fixedNow.minusMinutes(30));
        when(shifts.findActiveForUpdate(eq(driverId), anyCollection())).thenReturn(List.of(shift));
        when(breaks.findByShift_IdOrderByStartedAtAsc(shift.getId())).thenReturn(List.of(open));
        when(breaks.saveAndFlush(any(DriverAttendanceBreak.class))).thenAnswer(call -> call.getArgument(0));
        when(shifts.saveAndFlush(any(DriverAttendanceShift.class))).thenAnswer(call -> call.getArgument(0));

        AttendanceShiftView view = service.endBreak();

        assertEquals("OPEN", view.status());
        assertEquals(fixedNow, open.getEndedAt());
        assertEquals(30, open.getDurationMinutes());
        assertEquals(30, shift.getBreakMinutes());
        assertEquals(30, view.breakMinutes());
    }

    @Test
    void endBreakWithoutOpenBreakFailsWithDomainCode() {
        DriverAttendanceShift shift = activeShift(AttendanceShiftStatus.OPEN, fixedNow.minusHours(1));
        when(shifts.findActiveForUpdate(eq(driverId), anyCollection())).thenReturn(List.of(shift));
        when(breaks.findByShift_IdOrderByStartedAtAsc(shift.getId())).thenReturn(List.of());

        ConflictException error = assertThrows(ConflictException.class, () -> service.endBreak());
        assertEquals("ATTENDANCE_NO_ACTIVE_BREAK", error.getCode());
    }

    @Test
    void checkOutWhileOnBreakAutoClosesBreakAndComputesOvertime() {
        DriverAttendanceShift shift = activeShift(AttendanceShiftStatus.ON_BREAK,
                OffsetDateTime.parse("2026-12-16T00:30:00Z"));
        DriverAttendanceBreak open = new DriverAttendanceBreak();
        open.setId(UUID.randomUUID());
        open.setShift(shift);
        open.setBreakType(AttendanceBreakType.MEAL);
        open.setStartedAt(OffsetDateTime.parse("2026-12-16T09:00:00Z"));
        List<DriverAttendanceBreak> eventBreaks = new ArrayList<>();
        eventBreaks.add(open);
        when(shifts.findActiveForUpdate(eq(driverId), anyCollection())).thenReturn(List.of(shift));
        when(breaks.findByShift_IdOrderByStartedAtAsc(shift.getId())).thenReturn(eventBreaks);
        when(shifts.saveAndFlush(any(DriverAttendanceShift.class))).thenAnswer(call -> call.getArgument(0));

        AttendanceShiftView view = service.checkOut(new CheckOutRequest(
                new BigDecimal("10.0"), new BigDecimal("106.0"), "Bến xe", "Kết thúc"));

        assertEquals("COMPLETED", view.status());
        assertEquals(fixedNow, shift.getCheckOutAt());
        assertEquals(fixedNow, open.getEndedAt());
        assertEquals(60, open.getDurationMinutes());
        assertEquals(570, view.grossMinutes());
        assertEquals(60, view.breakMinutes());
        assertEquals(510, view.netWorkMinutes());
        assertEquals(480, view.regularMinutes());
        assertEquals(30, view.overtimeMinutes());
        assertNull(view.elapsedMinutes());
    }

    @Test
    void adminManualShiftCalculatesMinutesAndWritesApprovedAudit() {
        service = buildService(fixedNow);
        when(currentUserService.requireMappedEmployee()).thenReturn(
                new CurrentUserResponse("admin", "admin@test", "tenant", List.of("ADMIN"), actorId));
        when(shifts.findOverlapping(eq(driverId), any(), any(), any(), eq(AttendanceShiftStatus.VOIDED)))
                .thenReturn(List.of());
        when(shifts.saveAndFlush(any(DriverAttendanceShift.class))).thenAnswer(call -> {
            DriverAttendanceShift saved = call.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        when(adjustments.saveAndFlush(any(DriverAttendanceAdjustment.class)))
                .thenAnswer(call -> call.getArgument(0));

        AttendanceShiftView view = service.createManualShift(driverId, new ManualShiftRequest(
                OffsetDateTime.parse("2026-12-16T01:00:00Z"),
                OffsetDateTime.parse("2026-12-16T09:30:00Z"),
                60, null, null, "Kho A", "Kho B", "Chấm công hộ", null,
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
        when(currentUserService.requireMappedEmployee()).thenReturn(
                new CurrentUserResponse("admin", "admin@test", "tenant", List.of("ADMIN"), actorId));
        when(shifts.findOverlapping(eq(driverId), any(), any(), any(), eq(AttendanceShiftStatus.VOIDED)))
                .thenReturn(List.of(new DriverAttendanceShift()));

        ConflictException error = assertThrows(ConflictException.class,
                () -> service.createManualShift(driverId, new ManualShiftRequest(
                        OffsetDateTime.parse("2026-12-16T01:00:00Z"),
                        OffsetDateTime.parse("2026-12-16T09:00:00Z"),
                        0, null, null, null, null, null, null, "Trùng ca")));
        assertEquals("ATTENDANCE_SHIFT_OVERLAP", error.getCode());
        verify(shifts, never()).saveAndFlush(any());
    }

    @Test
    void adminUpdateShiftChecksExpectedVersionAndAuditsEdit() {
        when(currentUserService.requireMappedEmployee()).thenReturn(
                new CurrentUserResponse("admin", "admin@test", "tenant", List.of("ADMIN"), actorId));
        DriverAttendanceShift shift = completedShift();
        shift.setVersion(2L);
        when(shifts.findByIdAndEmployee_Id(shift.getId(), driverId)).thenReturn(Optional.of(shift));
        when(shifts.findOverlapping(eq(driverId), any(), any(), eq(shift.getId()),
                eq(AttendanceShiftStatus.VOIDED))).thenReturn(List.of());
        when(shifts.saveAndFlush(any(DriverAttendanceShift.class))).thenAnswer(call -> call.getArgument(0));
        when(adjustments.saveAndFlush(any(DriverAttendanceAdjustment.class)))
                .thenAnswer(call -> call.getArgument(0));

        ConflictException stale = assertThrows(ConflictException.class,
                () -> service.updateShift(driverId, shift.getId(), new UpdateShiftRequest(
                        OffsetDateTime.parse("2026-12-16T01:00:00Z"),
                        OffsetDateTime.parse("2026-12-16T10:00:00Z"),
                        30, null, null, null, null, null, null, "Sửa giờ", 1L)));
        assertEquals("CONCURRENT_MODIFICATION_CONFLICT", stale.getCode());

        AttendanceShiftView view = service.updateShift(driverId, shift.getId(), new UpdateShiftRequest(
                OffsetDateTime.parse("2026-12-16T01:00:00Z"),
                OffsetDateTime.parse("2026-12-16T10:00:00Z"),
                30, null, null, "Kho A", "Kho B", "Sửa giờ ra", null, "Sửa giờ", 2L));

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
    void driverSubmitsAdjustmentAndRejectsOverlap() {
        DriverAttendanceShift shift = completedShift();
        when(shifts.findByIdAndEmployee_Id(shift.getId(), driverId)).thenReturn(Optional.of(shift));
        when(adjustments.saveAndFlush(any(DriverAttendanceAdjustment.class))).thenAnswer(call -> {
            DriverAttendanceAdjustment saved = call.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        when(shifts.findOverlapping(eq(driverId), any(), any(), eq(shift.getId()),
                eq(AttendanceShiftStatus.VOIDED))).thenReturn(List.of());

        var view = service.submitMyAdjustment(new CreateAttendanceAdjustmentRequest(
                shift.getId(), "EDIT_TIME",
                OffsetDateTime.parse("2026-12-16T00:15:00Z"),
                OffsetDateTime.parse("2026-12-16T09:15:00Z"),
                45, "Quên check-out"));
        assertEquals("PENDING", view.status());
        assertEquals("EDIT_TIME", view.requestType());
        assertEquals(driverId, view.driverId());
        assertEquals(shift.getWorkDate(), view.shiftWorkDate());
        assertEquals(shift.getCheckInAt(), view.previousCheckInAt());
        assertEquals(60, view.previousBreakMinutes());

        when(shifts.findOverlapping(eq(driverId), any(), any(), eq(shift.getId()),
                eq(AttendanceShiftStatus.VOIDED))).thenReturn(List.of(new DriverAttendanceShift()));
        ConflictException overlap = assertThrows(ConflictException.class,
                () -> service.submitMyAdjustment(new CreateAttendanceAdjustmentRequest(
                        shift.getId(), "EDIT_TIME",
                        OffsetDateTime.parse("2026-12-16T00:15:00Z"),
                        OffsetDateTime.parse("2026-12-16T09:15:00Z"),
                        45, "Quên check-out")));
        assertEquals("ATTENDANCE_SHIFT_OVERLAP", overlap.getCode());
    }

    @Test
    void driverSubmitsManualShiftAdjustmentWithoutShiftId() {
        when(shifts.findOverlapping(eq(driverId), any(), any(), eq(null),
                eq(AttendanceShiftStatus.VOIDED))).thenReturn(List.of());
        when(adjustments.saveAndFlush(any(DriverAttendanceAdjustment.class))).thenAnswer(call -> {
            DriverAttendanceAdjustment saved = call.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        var view = service.submitMyAdjustment(new CreateAttendanceAdjustmentRequest(
                null, "MANUAL_SHIFT",
                OffsetDateTime.parse("2026-12-15T01:00:00Z"),
                OffsetDateTime.parse("2026-12-15T09:00:00Z"),
                null, "Quên chấm công hôm qua"));

        assertEquals("PENDING", view.status());
        assertEquals("MANUAL_SHIFT", view.requestType());
        assertNull(view.shiftId());
        assertEquals(OffsetDateTime.parse("2026-12-15T01:00:00Z"), view.requestedCheckInAt());
    }

    @Test
    void approveEditAdjustmentAppliesNewTimesAndBlocksSecondReview() {
        when(currentUserService.requireMappedEmployee()).thenReturn(
                new CurrentUserResponse("admin", "admin@test", "tenant", List.of("ADMIN"), actorId));
        DriverAttendanceShift shift = completedShift();
        DriverAttendanceAdjustment adjustment = new DriverAttendanceAdjustment();
        adjustment.setId(UUID.randomUUID());
        adjustment.setShift(shift);
        adjustment.setEmployee(driver);
        adjustment.setRequestType(AttendanceAdjustmentType.EDIT_TIME);
        adjustment.setStatus(AttendanceAdjustmentStatus.PENDING);
        adjustment.setPreviousCheckInAt(shift.getCheckInAt());
        adjustment.setPreviousCheckOutAt(shift.getCheckOutAt());
        adjustment.setPreviousBreakMinutes(shift.getBreakMinutes());
        adjustment.setRequestedCheckInAt(OffsetDateTime.parse("2026-12-16T01:00:00Z"));
        adjustment.setRequestedCheckOutAt(OffsetDateTime.parse("2026-12-16T10:00:00Z"));
        adjustment.setRequestedBreakMinutes(30);
        adjustment.setReason("Sửa giờ");
        adjustment.setRequestedBy(driverId);
        adjustment.setRequestedAt(fixedNow.minusHours(1));
        when(adjustments.findByIdForUpdate(adjustment.getId())).thenReturn(Optional.of(adjustment));
        when(shifts.findOverlapping(eq(driverId), any(), any(), eq(shift.getId()),
                eq(AttendanceShiftStatus.VOIDED))).thenReturn(List.of());
        when(shifts.saveAndFlush(any(DriverAttendanceShift.class))).thenAnswer(call -> call.getArgument(0));
        when(adjustments.saveAndFlush(any(DriverAttendanceAdjustment.class)))
                .thenAnswer(call -> call.getArgument(0));

        var view = service.approveAdjustment(adjustment.getId(), new ApproveAdjustmentRequest("Đồng ý"));

        assertEquals("APPROVED", view.status());
        assertEquals("Đồng ý", view.reviewNote());
        assertEquals(actorId, view.reviewedBy());
        assertEquals(fixedNow, view.reviewedAt());
        assertEquals(offset("2026-12-16T01:00:00Z"), shift.getCheckInAt());
        assertEquals(offset("2026-12-16T10:00:00Z"), shift.getCheckOutAt());
        assertTrue(shift.isAdjusted());
        assertEquals(540, shift.getGrossMinutes());
        assertEquals(30, shift.getBreakMinutes());
        assertEquals(510, shift.getNetWorkMinutes());
        assertEquals(480, shift.getRegularMinutes());
        assertEquals(30, shift.getOvertimeMinutes());

        ConflictException again = assertThrows(ConflictException.class,
                () -> service.approveAdjustment(adjustment.getId(), null));
        assertEquals("ATTENDANCE_ADJUSTMENT_ALREADY_REVIEWED", again.getCode());
    }

    @Test
    void approveManualShiftAdjustmentCreatesCompletedShift() {
        when(currentUserService.requireMappedEmployee()).thenReturn(
                new CurrentUserResponse("admin", "admin@test", "tenant", List.of("ADMIN"), actorId));
        DriverAttendanceAdjustment adjustment = new DriverAttendanceAdjustment();
        adjustment.setId(UUID.randomUUID());
        adjustment.setEmployee(driver);
        adjustment.setRequestType(AttendanceAdjustmentType.MANUAL_SHIFT);
        adjustment.setStatus(AttendanceAdjustmentStatus.PENDING);
        adjustment.setRequestedCheckInAt(OffsetDateTime.parse("2026-12-15T01:00:00Z"));
        adjustment.setRequestedCheckOutAt(OffsetDateTime.parse("2026-12-15T09:00:00Z"));
        adjustment.setRequestedBreakMinutes(0);
        adjustment.setReason("Quên chấm công");
        adjustment.setRequestedBy(driverId);
        adjustment.setRequestedAt(fixedNow.minusHours(1));
        when(adjustments.findByIdForUpdate(adjustment.getId())).thenReturn(Optional.of(adjustment));
        when(shifts.findOverlapping(eq(driverId), any(), any(), eq(null),
                eq(AttendanceShiftStatus.VOIDED))).thenReturn(List.of());
        when(shifts.saveAndFlush(any(DriverAttendanceShift.class))).thenAnswer(call -> {
            DriverAttendanceShift saved = call.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        when(adjustments.saveAndFlush(any(DriverAttendanceAdjustment.class)))
                .thenAnswer(call -> call.getArgument(0));

        var view = service.approveAdjustment(adjustment.getId(), null);

        assertEquals("APPROVED", view.status());
        assertNotNull(view.shiftId());
        assertNotNull(adjustment.getShift());
        assertEquals(AttendanceShiftStatus.COMPLETED, adjustment.getShift().getStatus());
        assertEquals(AttendanceShiftSource.ADMIN_MANUAL, adjustment.getShift().getSource());
        assertEquals(480, adjustment.getShift().getGrossMinutes());
        assertEquals(480, adjustment.getShift().getRegularMinutes());
        assertEquals(0, adjustment.getShift().getOvertimeMinutes());
    }

    @Test
    void rejectAdjustmentRequiresReviewNoteAndMarksRejected() {
        DriverAttendanceAdjustment adjustment = new DriverAttendanceAdjustment();
        adjustment.setId(UUID.randomUUID());
        adjustment.setEmployee(driver);
        adjustment.setRequestType(AttendanceAdjustmentType.VOID_SHIFT);
        adjustment.setStatus(AttendanceAdjustmentStatus.PENDING);
        adjustment.setReason("Hủy ca");
        adjustment.setRequestedAt(fixedNow.minusHours(1));
        when(adjustments.findByIdForUpdate(adjustment.getId())).thenReturn(Optional.of(adjustment));
        when(adjustments.saveAndFlush(any(DriverAttendanceAdjustment.class)))
                .thenAnswer(call -> call.getArgument(0));

        BadRequestException missingNote = assertThrows(BadRequestException.class,
                () -> service.rejectAdjustment(adjustment.getId(), new RejectAdjustmentRequest("  ")));
        assertEquals("ATTENDANCE_REVIEW_NOTE_REQUIRED", missingNote.getCode());
        verify(adjustments, never()).saveAndFlush(any());

        when(currentUserService.requireMappedEmployee()).thenReturn(
                new CurrentUserResponse("admin", "admin@test", "tenant", List.of("ADMIN"), actorId));
        var view = service.rejectAdjustment(adjustment.getId(), new RejectAdjustmentRequest("Không hợp lệ"));
        assertEquals("REJECTED", view.status());
        assertEquals("Không hợp lệ", view.reviewNote());
        assertEquals(actorId, view.reviewedBy());
        assertEquals(fixedNow, view.reviewedAt());
    }

    @Test
    void timelineAggregatesShiftsAndPendingAdjustments() {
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
        when(shifts.findTimeline(driverId, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 16),
                AttendanceShiftStatus.VOIDED)).thenReturn(List.of(first, second));
        when(shifts.findFirstByEmployee_IdAndStatusInOrderByCheckInAtDesc(eq(driverId), anyCollection()))
                .thenReturn(Optional.empty());
        when(breaks.findByShift_IdInOrderByStartedAtAsc(anyCollection())).thenReturn(List.of());
        when(adjustments.findByShift_IdInOrderByRequestedAtDesc(anyCollection())).thenReturn(List.of());
        when(adjustments.countByEmployee_IdAndStatus(driverId, AttendanceAdjustmentStatus.PENDING))
                .thenReturn(2L);

        var timeline = service.getTimeline(driverId, LocalDate.of(2026, 12, 10),
                LocalDate.of(2026, 12, 16), null);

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
        assertEquals(2, timeline.summary().pendingAdjustments());
    }

    @Test
    void adminEndpointsRejectNonDriverWithDomainCode() {
        Employee office = new Employee();
        office.setId(driverId);
        office.setEmployeeType(EmployeeType.OFFICE_STAFF);
        when(employees.findById(driverId)).thenReturn(Optional.of(office));
        when(employees.findByIdForUpdate(driverId)).thenReturn(Optional.of(office));

        ApiException readError = assertThrows(ApiException.class,
                () -> service.getTimeline(driverId, null, null, null));
        assertEquals(422, readError.getStatus().value());
        assertEquals("ATTENDANCE_DRIVER_ONLY", readError.getCode());

        ApiException writeError = assertThrows(ApiException.class,
                () -> service.createManualShift(driverId, new ManualShiftRequest(
                        fixedNow.minusHours(2), fixedNow.minusHours(1), 0,
                        null, null, null, null, null, null, "Test")));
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
        when(shifts.findByEmployeeIdsAndWorkDateBetween(anyCollection(),
                eq(LocalDate.of(2026, 12, 10)), eq(LocalDate.of(2026, 12, 16)),
                eq(AttendanceShiftStatus.VOIDED))).thenReturn(List.of(completed));
        when(shifts.findActiveByEmployeeIds(anyCollection(), anyCollection())).thenReturn(List.of());
        when(adjustments.countByEmployeeIdsAndStatus(anyCollection(), eq(AttendanceAdjustmentStatus.PENDING)))
                .thenReturn(List.<Object[]>of(new Object[]{driverId, 1L}));

        var page = service.getOverview(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 16),
                null, null, 1, 20, null);

        assertEquals(1, page.items().size());
        var row = page.items().getFirst();
        assertEquals(driverId, row.driverId());
        assertEquals("Nguyễn Văn A", row.driverName());
        assertEquals(1, row.totalShifts());
        assertEquals(1, row.completedShifts());
        assertEquals(480, row.totalGrossMinutes());
        assertEquals(1, row.pendingAdjustments());
        assertNull(row.activeShiftStatus());
    }

    private DriverAttendanceShift activeShift(AttendanceShiftStatus status, OffsetDateTime checkInAt) {
        DriverAttendanceShift shift = new DriverAttendanceShift();
        shift.setId(UUID.randomUUID());
        shift.setEmployee(driver);
        shift.setWorkDate(checkInAt.atZoneSameInstant(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate());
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

        TestDriverAttendanceService(DriverAttendanceShiftRepository shifts,
                DriverAttendanceBreakRepository breaks,
                DriverAttendanceAdjustmentRepository adjustments,
                EmployeeRepository employees,
                TruckRepository trucks,
                TripRepository trips,
                DriverAttendanceMapper mapper,
                CurrentUserService currentUserService,
                OffsetDateTime fixed) {
            super(shifts, breaks, adjustments, employees, trucks, trips, mapper,
                    currentUserService, "Asia/Ho_Chi_Minh", 480);
            this.fixed = fixed;
        }

        @Override
        OffsetDateTime now() {
            return fixed;
        }
    }
}
