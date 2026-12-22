package com.company.logicstic.repository;
import com.company.logicstic.entity.EmployeePayrollProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.LocalDate;
import com.company.logicstic.domain.payroll.WorkerClassification;
public interface EmployeePayrollProfileRepository extends JpaRepository<EmployeePayrollProfile,UUID> {
 List<EmployeePayrollProfile> findByEmployeeIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescProfileVersionDesc(UUID employee,LocalDate date);
 Optional<EmployeePayrollProfile> findTopByEmployeeIdOrderByProfileVersionDesc(UUID employee);
}
