package com.company.logicstic.repository;

import com.company.logicstic.entity.EmployeePayrollProfile;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeePayrollProfileRepository extends JpaRepository<EmployeePayrollProfile, UUID> {
    List<EmployeePayrollProfile>
            findByEmployeeIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescProfileVersionDesc(
                    UUID employee, LocalDate date);

    Optional<EmployeePayrollProfile> findTopByEmployeeIdOrderByProfileVersionDesc(UUID employee);
}
