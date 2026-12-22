package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverattendance.AttendanceAdjustmentView;
import com.company.logicstic.dto.driverattendance.AttendanceBreakView;
import com.company.logicstic.dto.driverattendance.AttendanceShiftView;
import com.company.logicstic.entity.AttendanceShiftStatus;
import com.company.logicstic.entity.DriverAttendanceAdjustment;
import com.company.logicstic.entity.DriverAttendanceBreak;
import com.company.logicstic.entity.DriverAttendanceShift;
import com.company.logicstic.entity.Employee;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class DriverAttendanceMapper {

    public static final int DEFAULT_STANDARD_SHIFT_MINUTES = 480;

    public AttendanceBreakView toBreakView(DriverAttendanceBreak item, OffsetDateTime now) {
        boolean open = item.getEndedAt() == null;
        Integer duration = item.getDurationMinutes();
        if (open) {
            duration = liveMinutesBetween(item.getStartedAt(), now);
        } else if (duration == null) {
            duration = minutesBetween(item.getStartedAt(), item.getEndedAt());
        }
        return new AttendanceBreakView(
                item.getId(),
                item.getBreakType() == null ? null : item.getBreakType().name(),
                item.getStartedAt(),
                item.getEndedAt(),
                duration,
                item.getLatitude(),
                item.getLongitude(),
                item.getNote(),
                open);
    }

    public AttendanceShiftView toShiftView(
            DriverAttendanceShift shift,
            List<DriverAttendanceBreak> breakItems,
            List<DriverAttendanceAdjustment> adjustmentItems,
            OffsetDateTime now) {
        List<DriverAttendanceBreak> breaks = breakItems == null ? List.of() : breakItems;
        List<DriverAttendanceAdjustment> adjustments = adjustmentItems == null ? List.of() : adjustmentItems;
        List<AttendanceBreakView> breakViews =
                breaks.stream().map(item -> toBreakView(item, now)).toList();
        List<AttendanceAdjustmentView> adjustmentViews =
                adjustments.stream().map(this::toAdjustmentView).toList();

        int standard = shift.getStandardShiftMinutes() == null
                ? DEFAULT_STANDARD_SHIFT_MINUTES
                : shift.getStandardShiftMinutes();
        int gross;
        int breakMinutes;
        int net;
        int regular;
        int overtime;
        Integer elapsed = null;
        boolean active =
                shift.getStatus() == AttendanceShiftStatus.OPEN || shift.getStatus() == AttendanceShiftStatus.ON_BREAK;
        if (active) {
            gross = liveMinutesBetween(shift.getCheckInAt(), now);
            breakMinutes = breakViews.stream()
                    .mapToInt(view -> view.durationMinutes() == null ? 0 : view.durationMinutes())
                    .sum();
            net = Math.max(0, gross - breakMinutes);
            regular = Math.min(net, standard);
            overtime = Math.max(0, net - standard);
            elapsed = gross;
        } else {
            gross = valueOrZero(shift.getGrossMinutes());
            breakMinutes = valueOrZero(shift.getBreakMinutes());
            net = valueOrZero(shift.getNetWorkMinutes());
            regular = valueOrZero(shift.getRegularMinutes());
            overtime = valueOrZero(shift.getOvertimeMinutes());
        }

        return new AttendanceShiftView(
                shift.getId(),
                shift.getEmployee() == null ? null : shift.getEmployee().getId(),
                shift.getWorkDate(),
                shift.getStatus() == null ? null : shift.getStatus().name(),
                shift.getSource() == null ? null : shift.getSource().name(),
                shift.getCheckInAt(),
                shift.getCheckInLatitude(),
                shift.getCheckInLongitude(),
                shift.getCheckInLocation(),
                shift.getCheckInNote(),
                shift.getCheckOutAt(),
                shift.getCheckOutLatitude(),
                shift.getCheckOutLongitude(),
                shift.getCheckOutLocation(),
                shift.getCheckOutNote(),
                shift.getTruck() == null ? null : shift.getTruck().getId(),
                shift.getTruck() == null ? null : shift.getTruck().getNumber(),
                shift.getTrip() == null ? null : shift.getTrip().getId(),
                gross,
                breakMinutes,
                net,
                regular,
                overtime,
                standard,
                elapsed,
                shift.isAdjusted(),
                shift.getVersion(),
                breakViews,
                adjustmentViews);
    }

    public AttendanceAdjustmentView toAdjustmentView(DriverAttendanceAdjustment adjustment) {
        Employee employee = adjustment.getEmployee();
        DriverAttendanceShift shift = adjustment.getShift();
        return new AttendanceAdjustmentView(
                adjustment.getId(),
                shift == null ? null : shift.getId(),
                employee == null ? null : employee.getId(),
                fullName(employee),
                shift == null ? null : shift.getWorkDate(),
                adjustment.getRequestType() == null
                        ? null
                        : adjustment.getRequestType().name(),
                adjustment.getStatus() == null ? null : adjustment.getStatus().name(),
                adjustment.getPreviousCheckInAt(),
                adjustment.getPreviousCheckOutAt(),
                adjustment.getPreviousBreakMinutes(),
                adjustment.getRequestedCheckInAt(),
                adjustment.getRequestedCheckOutAt(),
                adjustment.getRequestedBreakMinutes(),
                adjustment.getReason(),
                adjustment.getRequestedBy(),
                adjustment.getRequestedAt(),
                adjustment.getReviewedBy(),
                adjustment.getReviewedAt(),
                adjustment.getReviewNote(),
                adjustment.getCreatedAt());
    }

    public static String fullName(Employee employee) {
        if (employee == null) {
            return null;
        }
        String first =
                employee.getFirstName() == null ? "" : employee.getFirstName().trim();
        String last =
                employee.getLastName() == null ? "" : employee.getLastName().trim();
        return (first + " " + last).trim();
    }

    public static int minutesBetween(OffsetDateTime start, OffsetDateTime end) {
        if (start == null || end == null) {
            return 0;
        }
        long seconds = Duration.between(start, end).getSeconds();
        return (int) Math.max(0, seconds / 60);
    }

    public static int liveMinutesBetween(OffsetDateTime start, OffsetDateTime now) {
        if (start == null || now == null) {
            return 0;
        }
        long seconds = Duration.between(start, now).getSeconds();
        return (int) Math.max(0, seconds / 60);
    }

    private static int valueOrZero(Integer value) {
        return value == null ? 0 : value;
    }
}
