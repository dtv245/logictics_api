package com.company.logicstic.repository;
import com.company.logicstic.entity.PayrollRun;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import java.time.LocalDate;
import com.company.logicstic.domain.payroll.WorkerClassification;
public interface PayrollRunRepository extends JpaRepository<PayrollRun,UUID> {
 Optional<PayrollRun> findByRequestKey(String key);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("SELECT r FROM PayrollRun r WHERE r.id=:id")
 Optional<PayrollRun> findByIdForUpdate(@Param("id") UUID id);
}
