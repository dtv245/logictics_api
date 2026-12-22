package com.company.logicstic.repository;
import com.company.logicstic.entity.PayrollJurisdictionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import java.time.LocalDate;
import com.company.logicstic.domain.payroll.WorkerClassification;
public interface PayrollJurisdictionRepository extends JpaRepository<PayrollJurisdictionEntity,UUID> {
 Optional<PayrollJurisdictionEntity> findByCountryCodeAndSubdivisionCodeAndLocalityCode(String c,String s,String l);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("SELECT j FROM PayrollJurisdictionEntity j WHERE j.id=:id")
 Optional<PayrollJurisdictionEntity> findByIdForUpdate(@Param("id") UUID id);
}
