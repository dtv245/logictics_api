package com.company.logicstic.service.driver;

import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.EmployeeRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Finds an employee who is a driver. Office staff count as "not found" here. */
@Component
@RequiredArgsConstructor
public class DriverLookup {
    private final EmployeeRepository employees;

    public Employee require(UUID id) {
        return driver(employees.findById(id), id);
    }

    /** Locks the row, so changes to one driver's records run one after the other. */
    public Employee requireForUpdate(UUID id) {
        return driver(employees.findByIdForUpdate(id), id);
    }

    private static Employee driver(Optional<Employee> found, UUID id) {
        return found.filter(employee -> employee.getEmployeeType() == EmployeeType.DRIVER)
                .orElseThrow(() -> new ResourceNotFoundException("Driver not found: " + id));
    }
}
