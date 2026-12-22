package com.company.logicstic.repository;
import com.company.logicstic.entity.PayrollRunItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.LocalDate;
import com.company.logicstic.domain.payroll.WorkerClassification;
public interface PayrollRunItemRepository extends JpaRepository<PayrollRunItem,UUID> {
 @Query("SELECT i.payrollRun.id FROM PayrollRunItem i WHERE i.id=:id")
 Optional<UUID> findPayrollRunId(@Param("id") UUID id);
 List<PayrollRunItem> findByPayrollRunIdOrderById(UUID id);
 boolean existsBySettlementsId(UUID settlementId);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("SELECT i FROM PayrollRunItem i WHERE i.id=:id")
 Optional<PayrollRunItem> findByIdForUpdate(@Param("id") UUID id);
}
