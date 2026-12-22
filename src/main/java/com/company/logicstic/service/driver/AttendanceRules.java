package com.company.logicstic.service.driver;

import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ResourceNotFoundException;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

/** Checks that the attendance commands and the attendance reads share. */
final class AttendanceRules {
    private AttendanceRules() {}

    /** Unlike {@link DriverLookup}, an employee who is not a driver gets a 422 with its own code. */
    static Employee driver(Optional<Employee> found, UUID id) {
        Employee employee = found.orElseThrow(() -> new ResourceNotFoundException("Driver not found: " + id));
        if (employee.getEmployeeType() != EmployeeType.DRIVER) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "ATTENDANCE_DRIVER_ONLY",
                    "Attendance is only available for drivers");
        }
        return employee;
    }

    static ZoneId zone(String requested, String fallback) {
        String value = StringUtils.hasText(requested) ? requested.trim() : fallback;
        try {
            return ZoneId.of(value);
        } catch (DateTimeException invalid) {
            throw new BadRequestException("INVALID_ATTENDANCE_TIMEZONE", "Unsupported timezone: " + value);
        }
    }
}
