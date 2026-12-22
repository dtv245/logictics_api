package com.company.logicstic.repository;
import com.company.logicstic.entity.TenantPayrollSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.time.LocalDate;
import com.company.logicstic.domain.payroll.WorkerClassification;
public interface TenantPayrollSettingsRepository extends JpaRepository<TenantPayrollSettings,Integer> {
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("SELECT s FROM TenantPayrollSettings s WHERE s.id=1")
 Optional<TenantPayrollSettings> lockSettings();
}
